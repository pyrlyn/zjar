package sun.net.www.protocol.http;

import java.net.Authenticator;
import java.net.InetAddress;
import java.net.MalformedURLException;
import java.net.PasswordAuthentication;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A name and a password for a server or a proxy, and what they were asked for with. */
final class Passwords {
    /** Where some are good, and those that a request found there. The last one is at the begin. */
    static final class Known {
        /** The kind and the place. */
        private final String place;
        /** What is asked for begins with this. */
        private String path;
        private final Passwords words;
        /** Whether the program gave them for this request. */
        private boolean isNew;

        private Known(String place, String path, Passwords words) {
            this.place = place;
            this.path = path;
            this.words = words;
        }

        String value(String method, String asked) {
            return words.value(method, asked);
        }

        private boolean isFor(Challenge challenge) {
            return words.challenge.scheme.equals(challenge.scheme) && words.challenge.get("realm").equals(challenge.get("realm"));
        }

        /** The nearest directory that has both, except that `/a/` and `/a` have `/a`. */
        private void widen(String other) {
            if (path.endsWith("/") && other.startsWith(path)) return;
            int same = path.length() > other.length() && path.startsWith(other) ? other.length() : 0;
            for (int i = 0; i < other.length() && same < other.length() && i < path.length() && other.charAt(i) == path.charAt(i); i++) if (other.charAt(i) == '/') same = i + 1;
            path = path.substring(0, same);
        }
    }

    /** The first one that fits is taken: one for more paths comes before the others, and a newer one before those for the same. */
    private static final List<Known> all = new ArrayList<>();

    private static void add(Known one) {
        int at = 0;
        while (at < all.size() && !(all.get(at).place.equals(one.place) && all.get(at).path.startsWith(one.path))) at++;
        all.add(at, one);
    }

    /** What a server wants: `Digest realm="x", nonce="y"`. */
    private static final class Challenge {
        final String scheme;
        final Map<String, String> values = new HashMap<>();

        Challenge(String scheme) {
            this.scheme = scheme;
        }

        String get(String name) {
            return values.getOrDefault(name, "");
        }
    }

    /** The schemes that a proxy may not ask for, in small letters. Java does not give a name and a password to a proxy that everybody could read, unless the program wants it. */
    private static final List<String> NOT_FOR_TUNNELS = disabled("jdk.http.auth.tunneling.disabledSchemes", "Basic");
    private static final List<String> NOT_FOR_PROXIES = disabled("jdk.http.auth.proxying.disabledSchemes", "");

    /** Null for the one of all. */
    private final Authenticator owner;
    private final PasswordAuthentication words;
    private Challenge challenge;
    private String own;
    private int count;

    private Passwords(Authenticator owner, PasswordAuthentication words, Challenge challenge) {
        this.owner = owner;
        this.words = words;
        take(challenge);
    }

    private static List<String> disabled(String property, String usual) {
        List<String> all = new ArrayList<>();
        for (String one : System.getProperty(property, usual).split(",")) all.add(one.trim().toLowerCase(Locale.ROOT));
        return all;
    }

    private static boolean mayAnswer(boolean proxy, boolean tunnel, String scheme) {
        return !proxy || !(tunnel ? NOT_FOR_TUNNELS : NOT_FOR_PROXIES).contains(scheme);
    }

    private static boolean ofName(char c) {
        return c > ' ' && c < 127 && "()<>@,;:\\\"/[]?={}".indexOf(c) < 0;
    }

    private static List<Challenge> parse(String field) {
        List<Challenge> all = new ArrayList<>();
        int at = 0;
        while (at < field.length()) {
            int from = at;
            while (at < field.length() && ofName(field.charAt(at))) at++;
            if (from == at) {
                at++;
                continue;
            }
            String name = field.substring(from, at).toLowerCase(Locale.ROOT);
            while (at < field.length() && field.charAt(at) == ' ') at++;
            if (at == field.length() || field.charAt(at) != '=') {
                all.add(new Challenge(name));
                continue;
            }
            at++;
            while (at < field.length() && field.charAt(at) == ' ') at++;
            StringBuilder value = new StringBuilder();
            if (at < field.length() && field.charAt(at) == '"') {
                for (at++; at < field.length() && field.charAt(at) != '"'; at++) {
                    if (field.charAt(at) == '\\' && at + 1 < field.length()) at++;
                    value.append(field.charAt(at));
                }
                at++;
            } else {
                while (at < field.length() && ofName(field.charAt(at))) value.append(field.charAt(at++));
            }
            if (!all.isEmpty()) all.get(all.size() - 1).values.putIfAbsent(name, value.toString());
        }
        return all;
    }

    private static String digestName(Challenge challenge) {
        return switch (challenge.get("algorithm").toUpperCase(Locale.ROOT)) {
            case "", "MD5" -> "MD5";
            case "SHA-256" -> "SHA-256";
            default -> null;
        };
    }

    private static boolean known(Challenge challenge) {
        if (challenge.scheme.equals("basic")) return true;
        return challenge.scheme.equals("digest") && digestName(challenge) != null && (challenge.get("qop").isEmpty() || offersPlain(challenge));
    }

    /** Without the data in the sum. */
    private static boolean offersPlain(Challenge challenge) {
        for (String one : challenge.get("qop").split(",")) if (one.trim().equalsIgnoreCase("auth")) return true;
        return false;
    }

    /** The strongest that is known here, or null. */
    private static Challenge best(List<String> fields, boolean proxy, boolean tunnel) {
        Challenge best = null;
        for (String field : fields) {
            for (Challenge one : parse(field)) if (known(one) && mayAnswer(proxy, tunnel, one.scheme) && (best == null || best.scheme.equals("basic") && one.scheme.equals("digest"))) best = one;
        }
        return best;
    }

    private static String directory(String path) {
        return path.substring(0, path.lastIndexOf('/') + 1);
    }

    /** What to send without being asked, or null. */
    static Known before(Authenticator owner, String place, String path) {
        // It could be somewhere else.
        if (path.contains("/../") || path.endsWith("/..")) return null;
        synchronized (all) {
            for (Known one : all) if (one.words.owner == owner && one.place.equals(place) && path.startsWith(one.path)) return one;
        }
        return null;
    }

    /** The answer to what a server wants, or null. `tried` is the one that it refused just now. */
    static Known of(Authenticator owner, boolean proxy, boolean tunnel, String place, String host, boolean isLookedUp, int port, URL url, List<String> fields, Known tried) {
        Challenge challenge = best(fields, proxy, tunnel);
        if (challenge == null) return null;
        String path = proxy || url.getPath().isEmpty() ? "/" : url.getPath();
        boolean basic = challenge.scheme.equals("basic");
        synchronized (all) {
            if (tried != null && !basic && challenge.get("stale").equals("true")) {
                // They were right, but the server wants a new sum.
                tried.words.take(challenge);
                return tried;
            }
            refused(tried);
            for (Known one : all) {
                if (one.words.owner != owner || !one.place.equals(place) || !one.isFor(challenge)) continue;
                one.words.take(challenge);
                one.isNew = false;
                if (basic) one.widen(path);
                if (!basic && !proxy && challenge.values.containsKey("domain")) {
                    if (tried == null) add(one.words, url);
                } else {
                    all.remove(one);
                    add(one);
                }
                return one;
            }
        }
        PasswordAuthentication words = Authenticator.requestPasswordAuthentication(owner, host, isLookedUp ? address(host) : null, port, proxy && basic ? "http" : url.getProtocol(), challenge.get("realm"), challenge.scheme, url, proxy ? Authenticator.RequestorType.PROXY : Authenticator.RequestorType.SERVER);
        if (words == null) return null;
        Passwords its = new Passwords(owner, words, challenge);
        Known known = new Known(place, basic ? directory(path) : path, its);
        known.isNew = true;
        synchronized (all) {
            if (!proxy && challenge.values.containsKey("domain")) add(its, url);
            else add(known);
        }
        return known;
    }

    static void refused(Known tried) {
        // New words are wrong for all of the server.
        synchronized (all) {
            if (tried != null) all.removeIf(known -> known == tried || tried.isNew && known.words == tried.words && known.place.equals(tried.place));
        }
    }

    /** What a server says that they are good for too: `domain="/a http://other/b"`. */
    private static void add(Passwords words, URL url) {
        for (String one : words.challenge.get("domain").split(" ")) {
            if (one.isEmpty()) continue;
            URL other;
            try {
                other = new URL(url, one);
            } catch (MalformedURLException e) {
                continue;
            }
            String place = placeOf(other), path = other.getPath().isEmpty() ? "/" : other.getPath();
            Known its = new Known(place, path, words);
            for (Iterator<Known> i = all.iterator(); i.hasNext();) {
                Known known = i.next();
                if (!known.place.equals(place) || !known.path.equals(path)) continue;
                if (known.words.owner != words.owner || !known.isFor(words.challenge)) continue;
                i.remove();
                if (known.words == words) its = known;
            }
            add(its);
        }
    }

    static String placeOf(URL server) {
        return "server " + server.getHost().toLowerCase(Locale.ROOT) + ":" + (server.getPort() == -1 ? server.getDefaultPort() : server.getPort());
    }

    private static InetAddress address(String host) {
        try {
            return InetAddress.getByName(host);
        } catch (UnknownHostException e) {
            return null;
        }
    }

    private synchronized void take(Challenge challenge) {
        boolean goesOn = this.challenge != null && this.challenge.get("nonce").equals(challenge.get("nonce"));
        this.challenge = challenge;
        if (goesOn || !challenge.scheme.equals("digest")) return;
        count = 0;
        byte[] random = new byte[20];
        new SecureRandom().nextBytes(random);
        own = HexFormat.of().formatHex(random);
    }

    /** The value of the field. */
    private synchronized String value(String method, String place) {
        Charset charset = challenge.get("charset").equalsIgnoreCase("UTF-8") ? StandardCharsets.UTF_8 : StandardCharsets.ISO_8859_1;
        String name = words.getUserName();
        String word = new String(words.getPassword());
        if (challenge.scheme.equals("basic")) return "Basic " + Base64.getEncoder().encodeToString((name + ":" + word).getBytes(charset));
        String realm = challenge.get("realm");
        String nonce = challenge.get("nonce");
        String digest = digestName(challenge);
        boolean counted = !challenge.get("qop").isEmpty();
        String number = HexFormat.of().toHexDigits(++count);
        String secret = sum(digest, name + ":" + realm + ":" + word, charset);
        String asked = sum(digest, method + ":" + place, charset);
        String response = sum(digest, secret + ":" + nonce + ":" + (counted ? number + ":" + own + ":auth:" : "") + asked, charset);
        StringBuilder all = new StringBuilder("Digest username=").append(quoted(name)).append(", realm=").append(quoted(realm)).append(", nonce=").append(quoted(nonce));
        if (counted) all.append(", nc=").append(number);
        all.append(", uri=").append(quoted(place)).append(", response=\"").append(response).append("\", algorithm=").append(digest);
        if (challenge.values.containsKey("opaque")) all.append(", opaque=").append(quoted(challenge.get("opaque")));
        all.append(", cnonce=\"").append(own).append('"');
        if (counted) all.append(", qop=auth");
        return all.toString();
    }

    private static String quoted(String text) {
        return '"' + text.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    private static String sum(String digest, String text, Charset charset) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance(digest).digest(text.getBytes(charset)));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
