package java.net;

import java.nio.charset.StandardCharsets;

/** What a URI can hold where, and its escapes (RFC 2396, with the additions of `java.net.URI`). */
final class UriText {
    // Kinds of ASCII characters. A character has the bits of all that it is.
    static final int DIGIT = 1;
    static final int LETTER = 2;
    static final int HEX = 4;
    static final int MARK = 8;
    private static final int PUNCTUATION = 16;
    private static final int SLASH = 32;
    private static final int AT = 64;
    private static final int COLON = 128;
    private static final int QUESTION = 256;
    private static final int DOT = 512;
    private static final int SCHEME_SIGN = 1024;
    private static final int UNDERSCORE = 2048;
    private static final int PERCENT = 4096;
    /** Escapes, and characters that are not ASCII, no spaces and no controls. */
    static final int ESCAPED = 8192;
    private static final int BRACKET = 16384;

    static final int ALPHANUMERIC = DIGIT | LETTER;
    private static final int UNRESERVED = ALPHANUMERIC | MARK;
    static final int SCHEME = ALPHANUMERIC | SCHEME_SIGN;
    static final int USER = UNRESERVED | PUNCTUATION | COLON | ESCAPED;
    static final int REGISTRY = USER | AT;
    static final int PATH = USER | AT | SLASH;
    static final int ANY = PATH | QUESTION | BRACKET;
    static final int SERVER = USER | AT | BRACKET;
    static final int SERVER_WITH_PERCENT = SERVER | PERCENT;
    static final int SCOPE = ALPHANUMERIC | UNDERSCORE | DOT;

    private static final char[] DIGITS = {'0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'A', 'B', 'C', 'D', 'E', 'F'};

    private UriText() {}

    private static int kinds(char c) {
        if (c >= '0' && c <= '9') return DIGIT | HEX;
        if (c >= 'a' && c <= 'f' || c >= 'A' && c <= 'F') return LETTER | HEX;
        if (c >= 'g' && c <= 'z' || c >= 'G' && c <= 'Z') return LETTER;
        switch (c) {
            case '_': return MARK | UNDERSCORE;
            case '-': return MARK | SCHEME_SIGN;
            case '.': return MARK | SCHEME_SIGN | DOT;
            case '!': case '~': case '*': case '\'': case '(': case ')': return MARK;
            case ',': case ';': case '$': case '&': case '=': return PUNCTUATION;
            case '+': return PUNCTUATION | SCHEME_SIGN;
            case ':': return COLON;
            case '@': return AT;
            case '/': return SLASH;
            case '?': return QUESTION;
            case '[': case ']': return BRACKET;
            case '%': return PERCENT;
            default: return 0;
        }
    }

    static boolean is(char c, int allowed) {
        return (kinds(c) & allowed) != 0;
    }

    /** Whether a character that is not ASCII can stay as it is. */
    static boolean isOther(char c) {
        return c >= 0x80 && !Character.isSpaceChar(c) && !Character.isISOControl(c);
    }

    private static void escape(StringBuilder to, byte value) {
        to.append('%').append(DIGITS[value >> 4 & 15]).append(DIGITS[value & 15]);
    }

    private static void escapeCharacter(StringBuilder to, String text, int at, int size) {
        for (byte value : text.substring(at, at + size).getBytes(StandardCharsets.UTF_8)) escape(to, value);
    }

    /** Escapes what is not allowed. */
    static String quote(String text, int allowed) {
        StringBuilder quoted = null;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 0x80 ? is(c, allowed) : (allowed & ESCAPED) == 0 || isOther(c)) {
                if (quoted != null) quoted.append(c);
                continue;
            }
            if (quoted == null) quoted = new StringBuilder().append(text, 0, i);
            escapeCharacter(quoted, text, i, 1);
        }
        return quoted == null ? text : quoted.toString();
    }

    /** Escapes all that is not ASCII. */
    static String ascii(String text) {
        int first = 0;
        while (first < text.length() && text.charAt(first) < 0x80) first++;
        if (first == text.length()) return text;
        String composed = composed(text, false);
        StringBuilder made = new StringBuilder();
        for (byte value : composed.getBytes(StandardCharsets.UTF_8)) {
            if (value >= 0) made.append((char) value);
            else escape(made, value);
        }
        return made.toString();
    }

    /** With each character and its marks in one, if `apart` is false. */
    private static native String composed(String text, boolean apart);

    /** Replaces the escapes, except between brackets if those are kept. */
    static String decode(String text, boolean keepInBrackets) {
        if (text == null || text.indexOf('%') < 0) return text;
        StringBuilder decoded = new StringBuilder(text.length());
        boolean inBrackets = false;
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '[') inBrackets = true;
            else if (inBrackets && c == ']') inBrackets = false;
            if (c != '%' || inBrackets && keepInBrackets) {
                decoded.append(c);
                i++;
                continue;
            }
            int end = i;
            while (end < text.length() && text.charAt(end) == '%') end += 3;
            byte[] bytes = new byte[(end - i) / 3];
            for (int k = 0; k < bytes.length; k++, i += 3) {
                bytes[k] = (byte) (Character.digit(text.charAt(i + 1), 16) << 4 | Character.digit(text.charAt(i + 2), 16));
            }
            decoded.append(new String(bytes, StandardCharsets.UTF_8));
        }
        return decoded.toString();
    }

    private static char lower(char c) {
        return c >= 'A' && c <= 'Z' ? (char) (c + 32) : c;
    }

    private static char upper(char c) {
        return c >= 'a' && c <= 'z' ? (char) (c - 32) : c;
    }

    static boolean sameIgnoringCase(String a, String b) {
        if (a == null || b == null) return a == b;
        return a.length() == b.length() && compareIgnoringCase(a, b) == 0;
    }

    static int compareIgnoringCase(String a, String b) {
        if (a == b) return 0;
        if (a == null) return -1;
        if (b == null) return 1;
        for (int i = 0; i < a.length() && i < b.length(); i++) {
            int difference = lower(a.charAt(i)) - lower(b.charAt(i));
            if (difference != 0) return difference;
        }
        return a.length() - b.length();
    }

    static int compare(String a, String b) {
        if (a == b) return 0;
        if (a == null) return -1;
        return b == null ? 1 : a.compareTo(b);
    }

    /** Escapes are the same in upper and lower case. */
    static boolean same(String a, String b) {
        if (a == null || b == null) return a == b;
        if (a.indexOf('%') < 0) return a.equals(b);
        if (a.length() != b.length()) return false;
        for (int i = 0; i < a.length(); i++) {
            char c = a.charAt(i);
            if (c != b.charAt(i)) return false;
            if (c != '%') continue;
            for (int k = 0; k < 2; k++) {
                i++;
                if (lower(a.charAt(i)) != lower(b.charAt(i))) return false;
            }
        }
        return true;
    }

    static int hash(int hash, String text) {
        if (text == null) return hash;
        if (text.indexOf('%') < 0) return hash * 127 + text.hashCode();
        int own = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            own = 31 * own + c;
            if (c != '%') continue;
            for (int k = 0; k < 2; k++) own = 31 * own + upper(text.charAt(++i));
        }
        return hash * 127 + own;
    }

    static int hashIgnoringCase(int hash, String text) {
        if (text == null) return hash;
        for (int i = 0; i < text.length(); i++) hash = 31 * hash + lower(text.charAt(i));
        return hash;
    }
}
