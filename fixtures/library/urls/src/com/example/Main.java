package com.example;

import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;

/** The parts of addresses, right and wrong ones, alone and beside another one. */
public class Main {
    private static final String[] PARTS = {
        "http:", "HTTP:", "https:", "ftp:", "file:", "jar:", "jar:file:", "mailto:", "nix:", "url:", "URL:http:", ":", "//", "/", "///", "@", "user", "user:secret@",
        "example.com", "EXAMPLE.com", "localhost", "[::1]", "[::1", "[1.2.3.4]", "[fe80::1%lo0]", ":80", ":8080", ":-1", ":-2", ":", ":x", ":99999999999", "a", "b.txt", "..", ".", "/..", "/.", "/../", "/./",
        "?", "?q=1", "?/..", "#", "#ref", "#a#b", "!/", "!/a/../b", "x.jar!/", " ", "\t", "\uFF0F", "%20", "\u00e9", "+", ";", "*", "&", "=",
    };

    private static long seed = 17;

    private static int next(int bound) {
        seed = seed * 0x5DEECE66DL + 11 & (1L << 48) - 1;
        return (int) ((seed >>> 20) % bound);
    }

    private static String spec() {
        StringBuilder text = new StringBuilder();
        if (next(3) != 0) text.append(PARTS[next(11)]);
        if (next(2) != 0) text.append("//");
        for (int n = next(6); n > 0; n--) text.append(PARTS[next(PARTS.length)]);
        return text.toString();
    }

    private static void show(URL url) {
        System.out.println("  " + url);
        System.out.println("  " + url.getProtocol() + "|" + url.getAuthority() + "|" + url.getUserInfo() + "|" + url.getHost() + "|" + url.getPort() + "|" + url.getDefaultPort());
        System.out.println("  " + url.getFile() + "|" + url.getPath() + "|" + url.getQuery() + "|" + url.getRef());
    }

    private static URL made(URL context, String spec) {
        try {
            URL url = new URL(context, spec);
            show(url);
            try {
                System.out.println("  uri " + url.toURI().equals(new java.net.URI(url.toString())));
            } catch (java.net.URISyntaxException e) {
                System.out.println("  " + e);
            }
            return url;
        } catch (MalformedURLException e) {
            System.out.println("  " + e + " / " + e.getCause());
            return null;
        }
    }

    /** One of the program's own, which keeps what Java does with the parts. */
    private static final class Mine extends URLStreamHandler {
        protected URLConnection openConnection(URL u) {
            return new URLConnection(u) {
                public void connect() {
                    connected = true;
                }
            };
        }

        protected int getDefaultPort() {
            return 7;
        }

        protected void parseURL(URL u, String spec, int start, int limit) {
            System.out.println("  parse " + spec + " " + start + " " + limit);
            super.parseURL(u, spec, start, limit);
        }

        protected String toExternalForm(URL u) {
            return "<" + super.toExternalForm(u) + ">";
        }
    }

    private static void dots() {
        for (String context : new String[] {null, "http:/a/../b", "http:./c", "http:a/../b/c", "mailto:a@b", "http://h/x/y", "http://k@h:8080", "http:#q", "jar:file:x!/q/r", "jar:file://m:!/"}) {
            for (String spec : new String[] {"http:./a", "http:./a:b", "http:././a", "http:./.", "http:x/.././a", "file:./a?b:c", "jar:file:x!/a/../b", "a/../b", "a/./b", "./a", "../a", "a/..", "a/.", "a//b", "a/b/../../c", "/a/../b", "a/../../b", "..", ".", "/..", "/.", "//@@", "//b@c:9", "//"}) {
                System.out.println(spec + " beside " + context);
                try {
                    show(new URL(context == null ? null : new URL(context), spec));
                } catch (MalformedURLException e) {
                    System.out.println("  " + e);
                }
            }
        }
    }

    private static void hosts() {
        for (String host : new String[] {"", null, "a.b", "[::1]", "::1", "[x]", "a b", "a\nb", "a\rb", "a/b", "a\u007Fb", "\u2100"}) {
            for (String file : new String[] {"", "x", "/x?y#z", "x?y?z"}) {
                for (int port : new int[] {-2, -1, 0, 80, 70000}) {
                    System.out.println(host + " " + port + " " + file);
                    try {
                        show(new URL("http", host, port, file));
                    } catch (MalformedURLException e) {
                        System.out.println("  " + e);
                    }
                }
            }
        }
    }

    private static void own() throws Exception {
        Mine mine = new Mine();
        URL url = new URL(null, "mine://host/a/b?c#d", mine);
        show(url);
        show(new URL(url, "../e"));
        show(new URL("nix", "h", 5, "/f", mine));
        System.out.println(url.openConnection().getURL() == url);
        System.out.println(url.equals(new URL(null, "mine://host:7/a/b?c#d", mine)) + " " + url.sameFile(new URL(null, "mine://host/a/b?c#e", mine)));
        URL.setURLStreamHandlerFactory(protocol -> protocol.equals("made") ? new Mine() : null);
        show(new URL("made:/x"));
        show(new URL("file:/x"));
        try {
            URL.setURLStreamHandlerFactory(null);
            System.out.println("set");
            URL.setURLStreamHandlerFactory(null);
        } catch (Error e) {
            System.out.println(e);
        }
    }

    public static void main(String[] args) throws Exception {
        URL context = null;
        for (int i = 0; i < 1500; i++) {
            String spec = spec();
            if (next(4) == 0) context = null;
            System.out.println(i + " [" + spec + "] beside " + context);
            URL url = made(context, spec);
            if (url != null && context != null) System.out.println("  " + java.util.Objects.equals(url.getFile(), context.getFile()) + " " + url.equals(url) + " " + url.equals(null));
            if (url != null && next(3) != 0) context = url;
        }
        made(null, null);
        for (String[] pair : new String[][] {{"http://127.0.0.1/a", "http://127.0.0.1:80/a"}, {"http://127.0.0.1/a#b", "http://127.0.0.1/a"}, {"file:/a", "file://localhost/a"}, {"jar:file:/a.jar!/b", "jar:file:/a.jar!/b"}, {"jar:file:/a.jar!/b", "jar:file:/a.jar!/c"}, {"HTTP://127.0.0.1/", "http://127.0.0.1/"}, {"http:/a", "https:/a"}}) {
            URL a = new URL(pair[0]);
            URL b = new URL(pair[1]);
            System.out.println(a.equals(b) + " " + a.sameFile(b) + " " + (a.hashCode() == b.hashCode()));
        }
        System.out.println(new URL("file:/a/b").hashCode() + " " + new URL("jar:file:/a!/b#c").hashCode() + " " + new URL("http:/x#y").hashCode());
        dots();
        hosts();
        own();
    }
}
