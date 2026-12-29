package sun.net.www.protocol.jar;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.util.Objects;

/** The address of a JAR, `!/`, and the name of a file in it. */
public class Handler extends URLStreamHandler {
    protected URLConnection openConnection(URL u) throws IOException {
        return new JarURLConnection(u);
    }

    /** What stands after the protocol. */
    protected String file(URL u) {
        return u.getFile();
    }

    /** Where the last slash after a JAR is, or -1. */
    private static int endOfJar(String spec) {
        // The length first and this name, as Java says them.
        int at = spec.length() < 2 ? -1 : spec.lastIndexOf("!/");
        return at < 0 ? -1 : at + 1;
    }

    @SuppressWarnings("deprecation")
    protected void parseURL(URL u, String spec, int start, int limit) {
        int mark = spec.indexOf('#', limit);
        // With the spaces at the end.
        String ref = mark < 0 ? null : spec.substring(mark + 1);
        String rest = start < limit ? spec.substring(start, limit) : "";
        if (rest.regionMatches(true, 0, "jar:", 0, 4)) throw new NullPointerException("Nested JAR URLs are not supported");
        if (spec.regionMatches(true, 0, "jar:", 0, 4)) {
            int end = endOfJar(rest);
            if (end < 0) throw new NullPointerException("no !/ in spec");
            try {
                new URL(rest.substring(0, end - 1));
            } catch (MalformedURLException e) {
                throw new NullPointerException("invalid url: " + rest + " (" + e + ")");
            }
            // As it is written, with its dots.
            setURL(u, "jar", "", -1, rest, ref);
        } else if (mark == start) {
            setURL(u, "jar", "", -1, file(u), ref);
        } else {
            String file = beside(u, rest);
            int place = endOfJar(file);
            if (place >= 0) file = file.substring(0, place) + withoutDots(file.substring(place));
            setURL(u, "jar", "", -1, file, ref);
        }
    }

    private String beside(URL u, String rest) {
        // Java says this name.
        String ctxFile = file(u);
        if (rest.startsWith("/")) {
            int end = endOfJar(ctxFile);
            if (end < 0) throw new NullPointerException("malformed context url:" + u + ": no !/");
            return ctxFile.substring(0, end) + rest;
        }
        int end = ctxFile.lastIndexOf('/');
        if (end < 0) throw new NullPointerException("malformed context url:" + u);
        return ctxFile.substring(0, end + 1) + rest;
    }

    private static String withoutDots(String path) {
        StringBuilder kept = new StringBuilder(path.length());
        int from = 0;
        for (int to = path.indexOf('/', 1); to >= 0; to = path.indexOf('/', from + 1)) {
            String part = path.substring(from, to);
            if (part.equals("/..")) kept.setLength(Math.max(kept.lastIndexOf("/"), 0));
            else if (!part.equals("/.")) kept.append(part);
            from = to;
        }
        path = kept.append(path, from, path.length()).toString();
        while (path.endsWith("/..")) {
            // The first one, which can be the begin of a longer name.
            int first = path.indexOf("/..");
            int before = path.lastIndexOf('/', first - 1);
            path = path.substring(0, before < 0 ? first : before + 1);
        }
        return path.endsWith("/.") ? path.substring(0, path.length() - 1) : path;
    }

    protected boolean sameFile(URL u1, URL u2) {
        if (!u1.getProtocol().equals("jar") || !u2.getProtocol().equals("jar")) return false;
        // Java says these names.
        String file1 = file(u1);
        String file2 = file(u2);
        int end = file1.indexOf("!/");
        int otherEnd = file2.indexOf("!/");
        if (end < 0 || otherEnd < 0) return super.sameFile(u1, u2);
        if (!file1.substring(end).equals(file2.substring(otherEnd))) return false;
        try {
            return super.sameFile(new URL(file1.substring(0, end)), new URL(file2.substring(0, otherEnd)));
        } catch (MalformedURLException e) {
            return super.sameFile(u1, u2);
        }
    }

    protected int hashCode(URL u) {
        String file = file(u);
        int hash = Objects.hashCode(u.getProtocol());
        int end = file.indexOf("!/");
        if (end < 0) return hash + file.hashCode();
        String jar = file.substring(0, end);
        try {
            hash += new URL(jar).hashCode();
        } catch (MalformedURLException e) {
            hash += jar.hashCode();
        }
        return hash + file.substring(end + 2).hashCode();
    }
}
