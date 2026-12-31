package sun.net.www.protocol.http;

import java.net.Authenticator;
import java.net.InetAddress;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A name and a password that a server or a proxy took, and those of before. */
final class Passwords {
    /** The last one is at the begin. */
    private static final List<Passwords> all = new ArrayList<>();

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

    /** Null for the one of all. */
    private final Authenticator owner;
    /** The kind and the place. */
    private final String place;
    private final PasswordAuthentication words;
    private Challenge challenge;
    /** What it is good for begins with this. */
    private String directory;
    private String own;
    private int count;

    private Passwords(Authenticator owner, String place, PasswordAuthentication words, String directory) {
        this.owner = owner;
        this.place = place;
        this.words = words;
        this.directory = directory;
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
    private static Challenge best(List<String> fields) {
        Challenge best = null;
        for (String field : fields) {
            for (Challenge one : parse(field)) if (known(one) && (best == null || best.scheme.equals("basic") && one.scheme.equals("digest"))) best = one;
        }
        return best;
    }

    private static String directory(String path) {
        return path.substring(0, path.lastIndexOf('/') + 1);
    }

    /** What to send without being asked, or null. */
    static Passwords before(Authenticator owner, String place, String path) {
        if (path.isEmpty()) path = "/";
        // It could be somewhere else.
        if (path.contains("/../") || path.endsWith("/..")) return null;
        synchronized (all) {
            for (Passwords one : all) if (one.owner == owner && one.place.equals(place) && path.startsWith(one.directory)) return one;
        }
        return null;
    }

    private void widen(String path) {
        if (directory.startsWith(path)) return;
        int same = 0;
        for (int i = 0; i < path.length() && i < directory.length() && path.charAt(i) == directory.charAt(i); i++) if (path.charAt(i) == '/') same = i + 1;
        directory = directory.substring(0, same);
    }

    /** The answer to what a server wants, or null. `tried` is the one that it refused just now. */
    static Passwords of(Authenticator owner, boolean proxy, String place, String host, int port, URL url, List<String> fields, Passwords tried) {
        Challenge challenge = best(fields);
        if (challenge == null) return null;
        String path = proxy || url.getPath().isEmpty() ? "/" : url.getPath();
        synchronized (all) {
            if (tried != null) all.remove(tried);
            for (Passwords one : all) {
                if (one.owner != owner || !one.place.equals(place) || !one.challenge.scheme.equals(challenge.scheme) || !one.challenge.get("realm").equals(challenge.get("realm"))) continue;
                one.widen(path);
                one.take(challenge);
                return one;
            }
        }
        PasswordAuthentication words = Authenticator.requestPasswordAuthentication(owner, host, address(host), port, url.getProtocol(), challenge.get("realm"), challenge.scheme, url, proxy ? Authenticator.RequestorType.PROXY : Authenticator.RequestorType.SERVER);
        if (words == null) return null;
        Passwords its = new Passwords(owner, place, words, challenge.scheme.equals("digest") ? "/" : directory(path));
        its.take(challenge);
        synchronized (all) {
            all.add(0, its);
        }
        return its;
    }

    private static InetAddress address(String host) {
        try {
            return InetAddress.getByName(host);
        } catch (UnknownHostException e) {
            return null;
        }
    }

    private synchronized void take(Challenge challenge) {
        this.challenge = challenge;
        count = 0;
        if (!challenge.scheme.equals("digest")) return;
        byte[] random = new byte[20];
        new SecureRandom().nextBytes(random);
        own = HexFormat.of().formatHex(random);
    }

    /** The value of the field. */
    synchronized String value(String method, String place) {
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
