package com.example;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Addresses from parts in a random order, and the examples of RFC 2396 and of the class. */
public class Main {
    interface Maker {
        URI make() throws URISyntaxException;
    }

    static final String[] PIECES = {
        "http", ":", "/", "//", "?", "#", "@", "a", "b.c", "-", "1", "255", "256", ".", "..", "%41", "%4", "%zz", "[", "]", "::", "::1",
        "1:2:3:4:5:6:7:8", "[::1]", "[fe80::1%en0]", "1.2.3.4", " ", "\u00e9", "\u2028", "\u20ac", "%c3%a9", "%ff", "+", "=", "&", "$", "_", "~", "x",
        "host", ".com", ":80", "/a/b/../c", "./", "../", "|", "\"", "\\", "^", "%", "A", "%2F", "\u0001", "e\u0301", "user:pw@"
    };
    static final String[] PATHS = {
        "/a/b/c/d;p?q", "/a/b/", "a/b", "", "/", "..", "../g", "./g:h", "g;x=1/../y", "../../../g", "/./g", "/../g", "g.", "..g", "a//b", "//h/a",
        "a/./b/.", "a/..", "a/../b:c", "?y", "#s", "g?y/./x", "http:g", "a/b/../../..", "/a/b/../../.."
    };
    static final Random random = new Random(12345);

    static String text() {
        StringBuilder text = new StringBuilder();
        for (int i = random.nextInt(8); i > 0; i--) text.append(PIECES[random.nextInt(PIECES.length)]);
        return text.toString();
    }

    static String maybe() {
        int kind = random.nextInt(4);
        return kind == 0 ? null : kind == 1 ? "" : text();
    }

    static String all(URI it) {
        String parts = String.join("|", String.valueOf(it), it.getScheme(), it.getRawSchemeSpecificPart(), it.getSchemeSpecificPart(), it.getRawAuthority(), it.getAuthority(),
                it.getRawUserInfo(), it.getUserInfo(), it.getHost(), it.getRawPath(), it.getPath(), it.getRawQuery(), it.getQuery(), it.getRawFragment(), it.getFragment());
        return parts + "|" + it.getPort() + it.isAbsolute() + it.isOpaque() + it.hashCode() + "|" + it.toASCIIString();
    }

    static void print(String line) {
        StringBuilder out = new StringBuilder();
        for (char c : line.toCharArray()) {
            if (c < 32 || c > 126) out.append("\\u").append(Integer.toHexString(c));
            else out.append(c);
        }
        System.out.println(out);
    }

    static void print(String title, Maker maker) {
        try {
            print(title + all(maker.make()));
        } catch (URISyntaxException e) {
            print(title + e + "|" + e.getReason() + "|" + e.getIndex() + "|" + e.getInput());
        } catch (IllegalArgumentException e) {
            print(title + e + "|" + e.getCause());
        }
    }

    public static void main(String[] args) {
        List<URI> good = new ArrayList<>();
        for (int i = 0; i < 400; i++) {
            String text = (random.nextBoolean() ? "http://" : "") + text();
            print("text ", () -> {
                URI it = new URI(text);
                good.add(it);
                return it;
            });
            print("create ", () -> URI.create(text));
            print("normalize ", () -> new URI(text).normalize());
            print("server ", () -> new URI(text).parseServerAuthority());
            String a = random.nextBoolean() ? "http" : maybe(), b = maybe(), c = maybe(), d = maybe(), e = maybe();
            int port = random.nextInt(100) - 1;
            print("3 ", () -> new URI(a, b, c));
            print("4 ", () -> new URI(a, b, c, d));
            print("5 ", () -> new URI(a, b, c, d, e));
            print("7 ", () -> new URI(a, b, c, port, d, e, null));
        }
        for (int i = 0; i < 1500; i++) {
            URI a = good.get(random.nextInt(good.size())), b = good.get(random.nextInt(good.size()));
            print("resolve " + all(a.resolve(b)) + " relativize " + all(a.relativize(b)) + " " + a.equals(b) + " " + a.compareTo(b));
        }
        for (String base : new String[] {"http://a/b/c/d;p?q", "http://a", "x/y", "/x/y/", "file:/tmp/a", "http://a/b/c/../d/", "mailto:a@b.c"}) {
            for (String path : PATHS) {
                URI from = URI.create(base), to = from.resolve(path);
                print(base + " + " + path + " = " + all(to) + " " + from.relativize(to) + " " + URI.create(path).normalize());
            }
        }
        for (Maker maker : new Maker[] {() -> new URI(null), () -> URI.create(null), () -> URI.create("a").resolve((URI) null), () -> URI.create("a").relativize(null)}) {
            try {
                print(all(maker.make()));
            } catch (NullPointerException | URISyntaxException e) {
                print(e.getClass().getName());
            }
        }
    }
}
