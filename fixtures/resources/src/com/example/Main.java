package com.example;

import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.util.Enumeration;

/** Reads the resources that the arguments name. "null" stands for no name. */
public class Main {
    interface Call {
        long run() throws IOException;
    }

    private static int seed = 17;

    private static int random(int limit) {
        seed = seed * 1103515245 + 12345;
        return (seed >>> 16) % limit;
    }

    private static void show(String what, Call call) {
        try {
            System.out.println("  " + what + " " + call.run());
        } catch (IOException | RuntimeException e) {
            System.out.println("  " + what + " " + e);
        }
    }

    private static InputStream open(Class<?> from, String name) {
        InputStream in = null;
        try {
            in = from.getResourceAsStream(name);
            System.out.println(from.getName() + " [" + name + "] " + (in == null ? "is not there" : in.getClass().getName()));
        } catch (NullPointerException e) {
            System.out.println(from.getName() + " " + e);
        }
        return in;
    }

    private static long sum(byte[] bytes, int count) {
        long sum = count;
        for (int i = 0; i < count; i++) sum = sum * 31 + bytes[i];
        return sum;
    }

    private static void step(InputStream in) {
        int count = random(40) - 2;
        switch (random(16)) {
            case 0, 1, 2 -> show("read", in::read);
            case 3, 4, 5 -> show("part", () -> {
                byte[] bytes = new byte[random(60)];
                int from = random(12) - 1;
                int read = in.read(bytes, from, count);
                return read * 1_000_000_007L + sum(bytes, bytes.length);
            });
            case 6 -> show("array", () -> {
                byte[] bytes = new byte[random(30)];
                return in.read(bytes) * 1_000_000_007L + sum(bytes, bytes.length);
            });
            case 7, 8 -> show("skip " + count, () -> in.skip(count));
            case 9 -> show("skip far", () -> in.skip(random(3) == 0 ? Long.MAX_VALUE : 1L << 33));
            case 10 -> show("no array", () -> in.read(null, random(3) - 1, count));
            case 11 -> show("no array", () -> in.read(null));
            case 12 -> show("mark", () -> {
                in.mark(random(50));
                return in.markSupported() ? 1 : 0;
            });
            case 13 -> show("reset", () -> {
                in.reset();
                return 0;
            });
            case 14 -> show("rest", () -> {
                byte[] bytes = in.readAllBytes();
                return sum(bytes, bytes.length);
            });
            default -> {
                if (random(4) == 0) show("close", () -> {
                    in.close();
                    return 0;
                });
            }
        }
        show("available", in::available);
    }

    private static void read(Class<?> from, String name) throws IOException {
        try (InputStream in = open(from, name)) {
            if (in == null) return;
            byte[] all = in.readAllBytes();
            System.out.println("  " + all.length + " " + sum(all, all.length));
            if (all.length < 100) System.out.println("  " + new String(all).trim());
        }
        InputStream back = open(from, name);
        show("too far back", () -> back.skip(-1));
        show("far", () -> back.skip(Long.MAX_VALUE));
        show("available", back::available);
        show("further", () -> back.skip(Long.MAX_VALUE));
        show("available", back::available);
        show("too far back", () -> back.skip(Long.MIN_VALUE));
        show("available", back::available);
        show("rest", () -> back.readAllBytes().length);
        show("back", () -> back.skip(-2));
        show("close", () -> {
            back.close();
            return 0;
        });
        show("available", back::available);
        show("read", back::read);
        show("back", () -> back.skip(-1));
        show("close", () -> {
            back.close();
            return 0;
        });
        show("available", back::available);
        show("read", back::read);
        for (int round = 0; round < 12; round++) {
            InputStream in = open(from, name);
            for (int i = random(25); i >= 0; i--) step(in);
        }
    }

    private static void address(URL url, URL same) throws IOException {
        if (url == null) {
            System.out.println("  no address");
            return;
        }
        System.out.println("  " + url.getProtocol() + " [" + url.getHost() + "] " + url.getPort() + " " + url.getDefaultPort() + " " + url.getQuery() + " " + url.getRef() + " " + url.getUserInfo() + " " + url.equals(same) + " " + (url.hashCode() == same.hashCode()));
        try (InputStream in = url.openStream()) {
            byte[] all = in.readAllBytes();
            System.out.println("  " + sum(all, all.length));
        }
        URLConnection connection = url.openConnection();
        connection.setUseCaches(false);
        connection.setRequestProperty("a", "b");
        System.out.println("  " + (connection.getURL() == url) + " " + connection.getUseCaches() + " " + connection.getRequestProperty("a") + " " + connection.getRequestProperties());
        System.out.println("  " + connection.getContentLength() + " " + connection.getContentLengthLong() + " " + connection.getContentType() + " " + connection.getContentEncoding() + " " + connection.getExpiration() + " " + connection.getDate() + " " + connection.getHeaderField("server"));
        try (InputStream in = connection.getInputStream()) {
            byte[] all = in.readAllBytes();
            System.out.println("  " + sum(all, all.length));
        }
    }

    /** Every place that has the name, in the order of the class path. */
    private static void addresses(ClassLoader loader, String name) throws IOException {
        address(loader.getResource(name), loader.getResource(name));
        Enumeration<URL> all = loader.getResources(name);
        Enumeration<URL> again = loader.getResources(name);
        while (all.hasMoreElements()) {
            URL one = all.nextElement();
            address(one, again.nextElement());
        }
        System.out.println("  " + again.hasMoreElements());
    }

    /** What loaders find. They take the name from the root. */
    private static void load(String[] names) throws IOException {
        ClassLoader app = Main.class.getClassLoader();
        for (String name : names) {
            if (name.endsWith("/")) continue; // the program stops for some of them
            for (ClassLoader loader : new ClassLoader[] {app, app.getParent(), new ClassLoader() {}, new ClassLoader(null) {}}) {
                try (InputStream in = loader.getResourceAsStream(name)) {
                    byte[] all = in == null ? null : in.readAllBytes();
                    System.out.println("[" + name + "] " + (in == null ? "is not there" : in.getClass().getName() + " " + sum(all, all.length)));
                }
                addresses(loader, name);
            }
        }
    }

    /** What the address of a resource does not have, since the file is a part of the program. */
    private static void use(URL url, String how) throws IOException {
        System.out.println(switch (how) {
            case "text" -> url.toString();
            case "path" -> url.getPath();
            case "beside" -> new URL(url, "other").getProtocol();
            case "jar" -> ((JarURLConnection) url.openConnection()).getJarFile().getName();
            default -> url.openConnection().getLastModified();
        });
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 2 && args[0].equals("address")) {
            use(Main.class.getResource("text.txt"), args[1]);
            return;
        }
        if (args.length > 0 && args[0].equals("loaders")) load(args);
        for (String arg : args) {
            String name = arg.equals("null") ? null : arg;
            read(Main.class, name);
            if (name != null && !name.endsWith("/")) address(Main.class.getResource(name), Main.class.getResource(name));
            open(Main[][].class, name);
            open(Inner.Deep.class, name);
            open(String.class, name);
            open(int.class, name);
            open(long[].class, name);
            open(Main[].class.getSuperclass(), name);
        }
        open(String.class, "\uD83D\uDE00");
        open(Main.class, "\uE000");
        for (String name : new String[] {"/top", "/com/example/text.txt"}) {
            Object in = Main.class.getResourceAsStream(name);
            try {
                Runnable runnable = (Runnable) in;
                System.out.println(runnable);
            } catch (ClassCastException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    static class Inner {
        record Deep() {
        }
    }
}
