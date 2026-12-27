package com.example;

import java.io.Closeable;
import java.io.IOException;

/** `try` with resources, whose `close` can throw too. */
public final class Main {
    static final RuntimeException SAVED = new RuntimeException("saved");

    static class Resource implements AutoCloseable {
        final String name;
        final int how;

        Resource(String name, int how) {
            System.out.println("open " + name);
            if (how == 9) throw new IllegalStateException("open " + name);
            this.name = name;
            this.how = how;
        }

        @Override
        public void close() throws IOException {
            System.out.println("close " + name);
            if (how == 1) throw new IOException("close " + name);
            if (how == 2) throw new Error("close " + name, new IOException("inner"));
            if (how == 3) throw SAVED;
        }
    }

    static class Quiet implements Closeable {
        int closed;

        @Override
        public void close() {
            System.out.println("closed " + ++closed);
        }
    }

    static int use(int first, int second, int body) throws Exception {
        try (Resource one = new Resource("one", first);
                Resource none = null;
                Resource two = new Resource("two", second)) {
            System.out.println("body " + one.name + (none == null) + two.name);
            if (body == 1) throw SAVED;
            if (body == 2) return 2;
        } finally {
            System.out.println("finally");
        }
        return 0;
    }

    static void show(Throwable t, String indent) {
        System.out.println(indent + t);
        if (t.getCause() != null) show(t.getCause(), indent + "  cause ");
        for (Throwable s : t.getSuppressed()) show(s, indent + "  suppressed ");
    }

    public static void main(String[] args) throws Exception {
        for (int first = 0; first < 4; first++) {
            for (int second = 0; second < 5; second++) {
                for (int body = 0; body < 3; body++) {
                    System.out.println(first + " " + second + " " + body);
                    try {
                        System.out.println(use(first, second == 4 ? 9 : second, body));
                    } catch (Throwable t) {
                        if (t != SAVED) show(t, "");
                        System.out.println(t == SAVED);
                    }
                }
            }
        }
        System.out.println(SAVED.getSuppressed().length);
        Quiet quiet = new Quiet();
        try (quiet) {
            quiet.close();
        }
        try (AutoCloseable again = quiet) {
            System.out.println(again instanceof Closeable);
        }
    }
}
