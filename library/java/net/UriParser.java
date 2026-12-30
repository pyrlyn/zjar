package java.net;

/** Reads the parts of a URI. Those that it does not have stay `null`, and the port `-1`. */
final class UriParser {
    private final String input;
    private final int length;

    String scheme;
    String specific;
    String authority;
    String user;
    String host;
    int port = -1;
    String path;
    String query;
    String fragment;

    UriParser(String input) {
        this.input = input;
        this.length = input.length();
    }

    private URISyntaxException error(String reason, int at) {
        return new URISyntaxException(input, reason, at);
    }

    private boolean at(int i, int end, char c) {
        return i < end && input.charAt(i) == c;
    }

    private boolean at(int i, int end, String text) {
        return text.length() <= end - i && input.startsWith(text, i);
    }

    /** The first place of one of the characters, or the end. */
    private int find(int from, int end, String stops) {
        while (from < end && stops.indexOf(input.charAt(from)) < 0) from++;
        return from;
    }

    /** The first place of something that is not allowed, or the end. */
    private int skip(int from, int end, int allowed) throws URISyntaxException {
        while (from < end) {
            char c = input.charAt(from);
            if (UriText.is(c, allowed)) {
                from++;
            } else if ((allowed & UriText.ESCAPED) == 0) {
                break;
            } else if (c == '%') {
                if (from + 3 > end || !UriText.is(input.charAt(from + 1), UriText.HEX) || !UriText.is(input.charAt(from + 2), UriText.HEX))
                    throw error("Malformed escape pair", from);
                from += 3;
            } else if (UriText.isOther(c)) {
                from++;
            } else {
                break;
            }
        }
        return from;
    }

    private void check(int from, int end, int allowed, String what) throws URISyntaxException {
        int stop = skip(from, end, allowed);
        if (stop < end) throw error("Illegal character in " + what, stop);
    }

    void parse(boolean server) throws URISyntaxException {
        int start = 0;
        int p = find(0, length, "/?#:");
        if (at(p, length, ':')) {
            if (p == 0) throw error("Expected scheme name", 0);
            if (!UriText.is(input.charAt(0), UriText.LETTER)) throw error("Illegal character in scheme name", 0);
            check(1, p, UriText.SCHEME, "scheme name");
            scheme = input.substring(0, p);
            start = ++p;
            if (at(p, length, '/')) {
                p = parseHierarchy(p, server);
            } else {
                int end = find(p, length, "#");
                if (end <= p) throw error("Expected scheme-specific part", p);
                check(p, end, UriText.ANY, "opaque part");
                p = end;
            }
        } else {
            p = parseHierarchy(0, server);
        }
        specific = input.substring(start, p);
        if (at(p, length, '#')) {
            check(p + 1, length, UriText.ANY, "fragment");
            fragment = input.substring(p + 1);
        }
    }

    private int parseHierarchy(int p, boolean server) throws URISyntaxException {
        if (at(p, length, "//")) {
            p += 2;
            int end = find(p, length, "/?#");
            if (end > p) {
                parseAuthority(p, end, server);
                p = end;
            } else if (end >= length) {
                throw error("Expected authority", p);
            }
        }
        int end = find(p, length, "?#");
        check(p, end, UriText.PATH, "path");
        path = input.substring(p, end);
        p = end;
        if (at(p, length, '?')) {
            p++;
            end = find(p, length, "#");
            check(p, end, UriText.ANY, "query");
            query = input.substring(p, end);
            p = end;
        }
        return p;
    }

    private void parseAuthority(int start, int end, boolean server) throws URISyntaxException {
        URISyntaxException failure = null;
        // An IPv6 address can have a percent sign before its scope. Java takes one without an address too.
        boolean asServer = skip(start, end, input.charAt(start) == ']' ? UriText.SERVER : UriText.SERVER_WITH_PERCENT) == end;
        boolean asRegistry = skip(start, end, UriText.REGISTRY) == end;
        if (asRegistry && !asServer) {
            authority = input.substring(start, end);
            return;
        }
        if (asServer) {
            try {
                parseServer(start, end);
                authority = input.substring(start, end);
                return;
            } catch (URISyntaxException e) {
                user = null;
                host = null;
                port = -1;
                if (server) throw e;
                failure = e;
            }
        }
        if (asRegistry) {
            authority = input.substring(start, end);
        } else if (failure != null) {
            throw failure;
        } else {
            throw error("Illegal character in authority", start);
        }
    }

    private void parseServer(int start, int end) throws URISyntaxException {
        int p = start;
        int sign = find(p, end, "/?#@");
        if (at(sign, end, '@')) {
            check(p, sign, UriText.USER, "user info");
            user = input.substring(p, sign);
            p = sign + 1;
        }
        if (at(p, end, '[')) {
            p++;
            int close = find(p, end, "/?#]");
            if (close <= p || !at(close, end, ']')) throw error("Expected closing bracket for IPv6 address", close);
            int percent = find(p, close, "%");
            if (percent < close) {
                parseVersion6(p, percent);
                if (percent + 1 == close) throw new URISyntaxException(input, "scope id expected");
                check(percent + 1, close, UriText.SCOPE, "scope id");
            } else {
                parseVersion6(p, close);
            }
            host = input.substring(p - 1, close + 1);
            p = close + 1;
        } else {
            int stop = parseVersion4(p, end);
            p = stop > p ? stop : parseHostName(p, end);
        }
        if (at(p, end, ':')) {
            p++;
            int stop = find(p, end, "/");
            if (stop > p) {
                check(p, stop, UriText.DIGIT, "port number");
                try {
                    port = Integer.parseInt(input.substring(p, stop));
                } catch (NumberFormatException e) {
                    throw error("Malformed port number", p);
                }
                p = stop;
            }
        } else if (p < end) {
            throw error("Expected port number", p);
        }
    }

    /** The end of a number up to 255, or -1. */
    private int parseByte(int from, int end) throws URISyntaxException {
        int stop = skip(from, end, UriText.DIGIT);
        if (stop <= from) return stop;
        long value = 0;
        for (int i = from; i < stop && value <= 255; i++) value = 10 * value + input.charAt(i) - '0';
        return value > 255 ? from : stop;
    }

    /** The end of the four numbers, or -1 if they are not there. */
    private int scanVersion4(int start, int end, boolean strict) throws URISyntaxException {
        int stop = start;
        while (stop < end && (UriText.is(input.charAt(stop), UriText.DIGIT) || input.charAt(stop) == '.')) stop++;
        if (stop <= start || strict && stop != end) return -1;
        int p = start;
        for (int i = 0; i < 4; i++) {
            if (i > 0) {
                if (!at(p, stop, '.')) throw error("Malformed IPv4 address", p);
                p++;
            }
            int next = parseByte(p, stop);
            if (next <= p) throw error("Malformed IPv4 address", p);
            p = next;
        }
        if (p < stop) throw error("Malformed IPv4 address", p);
        return p;
    }

    private int parseVersion4(int start, int end) {
        int stop;
        try {
            stop = scanVersion4(start, end, false);
        } catch (URISyntaxException e) {
            return -1;
        }
        // Something else after it makes it a name.
        if (stop > start && stop < end && input.charAt(stop) != ':') return -1;
        if (stop > start) host = input.substring(start, stop);
        return stop;
    }

    private int parseHostName(int start, int end) throws URISyntaxException {
        int p = start;
        int label = -1;
        do {
            int stop = skip(p, end, UriText.ALPHANUMERIC);
            if (stop <= p) break;
            label = p;
            p = stop;
            // Dashes only inside.
            while (p < end && (UriText.is(input.charAt(p), UriText.ALPHANUMERIC) || input.charAt(p) == '-')) p++;
            if (input.charAt(p - 1) == '-') throw error("Illegal character in hostname", p - 1);
            if (!at(p, end, '.')) break;
            p++;
        } while (p < end);
        if (p < end && !at(p, end, ':')) throw error("Illegal character in hostname", p);
        if (label < 0) throw error("Expected hostname", start);
        // The last label of several begins with a letter.
        if (label > start && !UriText.is(input.charAt(label), UriText.LETTER)) throw error("Illegal character in hostname", label);
        host = input.substring(start, p);
        return p;
    }

    // The bytes of the IPv6 address that is being read.
    private int size;

    private void parseVersion6(int start, int end) throws URISyntaxException {
        size = 0;
        boolean gap = false;
        int p = parseGroups(start, end);
        if (at(p, end, "::")) {
            gap = true;
            int after = p + 2;
            p = parseGroups(after, end);
            if (p == after && p < end) p = parseLastFour(p, end, "hex digits or IPv4 address");
            else if (at(p, end, ':')) p = parseLastFour(p + 1, end, "hex digits or IPv4 address");
        } else if (p > start && at(p, end, ':')) {
            p = parseLastFour(p + 1, end, "IPv4 address");
        }
        if (p < end || start == end) throw error("Malformed IPv6 address", start);
        if (size > 16) throw error("IPv6 address too long", start);
        if (size < 16 && !gap) throw error("IPv6 address too short", start);
        if (size == 16 && gap) throw error("Malformed IPv6 address", start);
    }

    /** Hexadecimal numbers with colons between them. Stops before `::` and before an IPv4 address. */
    private int parseGroups(int start, int end) throws URISyntaxException {
        int p = start;
        while (p == start || at(p, end, ':') && !at(p, end, "::")) {
            int from = p == start ? p : p + 1;
            int stop = skip(from, end, UriText.HEX);
            if (stop == from) {
                if (p == start) return start;
                throw error("Expected digits for an IPv6 address", from);
            }
            if (at(stop, end, '.')) return p;
            if (stop > from + 4) throw error("IPv6 hexadecimal digit sequence too long", from);
            size += 2;
            p = stop;
        }
        return p;
    }

    private int parseLastFour(int start, int end, String expected) throws URISyntaxException {
        int stop = scanVersion4(start, end, true);
        if (stop <= start) throw error("Expected " + expected, start);
        size += 4;
        return stop;
    }
}
