package jdk.internal.net.http;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** What servers and proxies took from a client. Java knows only `Basic` here. */
final class Passwords {
    private record Known(String place, String directory, String value) {}

    private final List<Known> all = new ArrayList<>();

    /** For a request to this path, or null. */
    synchronized String find(String place, String path) {
        for (Known one : all) if (one.place.equals(place) && path.startsWith(one.directory)) return one.value;
        return null;
    }

    private static String directory(String path) {
        return path.substring(0, path.lastIndexOf('/') + 1);
    }

    synchronized void took(String place, String path, String value) {
        refused(place, path);
        all.add(0, new Known(place, directory(path), value));
    }

    synchronized void refused(String place, String path) {
        for (int i = all.size() - 1; i >= 0; i--) if (all.get(i).place.equals(place) && path.startsWith(all.get(i).directory)) all.remove(i);
    }

    static String basic(String name, char[] password) {
        return "Basic " + Base64.getEncoder().encodeToString((name + ":" + new String(password)).getBytes(StandardCharsets.ISO_8859_1));
    }

    /** The one that asks for `Basic`, or null. */
    static String challenge(List<String> fields) {
        for (String field : fields) if (field.regionMatches(true, 0, "Basic", 0, 5) && (field.length() == 5 || field.charAt(5) == ' ')) return field;
        return null;
    }

    /** Null if it names none. */
    static String realm(String challenge) {
        for (int i = 5; i + 6 <= challenge.length(); i++) {
            if (!challenge.regionMatches(true, i, "realm=", 0, 6) || challenge.charAt(i - 1) != ' ' && challenge.charAt(i - 1) != ',') continue;
            StringBuilder realm = new StringBuilder();
            int at = i + 6;
            boolean quoted = at < challenge.length() && challenge.charAt(at) == '"';
            if (quoted) at++;
            for (; at < challenge.length(); at++) {
                char c = challenge.charAt(at);
                if (quoted ? c == '"' : c == ',' || c == ' ') break;
                if (quoted && c == '\\' && at + 1 < challenge.length()) c = challenge.charAt(++at);
                realm.append(c);
            }
            return realm.toString();
        }
        return null;
    }
}
