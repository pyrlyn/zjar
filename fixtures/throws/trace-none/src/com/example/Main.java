package com.example;

/** Exceptions that never get a trace. */
public class Main {
    static final class Plain extends RuntimeException {
        Plain(String message, Throwable cause) {
            super(message, cause, true, false);
        }
    }

    static String none;

    static class ByMissing {
        static boolean value = "text".contains(none);
    }

    static class ByPlain {
        static int value = fail();

        static int fail() {
            throw new Plain("first", null);
        }
    }

    public static void main(String[] args) {
        for (int i = 0; i < 4; i++) {
            try {
                System.out.println(i % 2 == 0 ? ByMissing.value : ByPlain.value == 0);
            } catch (Throwable e) {
                e.printStackTrace(System.out);
            }
        }
        Plain plain = new Plain("one", new Plain("two", null));
        System.out.println(plain.getStackTrace().length);
        plain.printStackTrace(System.out);
        throw new Plain("last", new IllegalStateException("has one", new Plain("has none", new RuntimeException("end"))));
    }
}
