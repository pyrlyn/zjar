package com.example;

/** `addSuppressed`, `getSuppressed`, `initCause` and the constructor that turns suppression off. */
public final class Main {
    static class Plain extends Exception {
        Plain(boolean suppression, boolean trace) {
            super("plain", null, suppression, trace);
        }

        @Override
        public Throwable fillInStackTrace() {
            System.out.println("fill");
            return this;
        }
    }

    static class Loud extends AssertionError {
        Loud(Object detail) {
            super(detail);
        }

        @Override
        public Throwable initCause(Throwable cause) {
            System.out.println("initCause " + cause);
            return super.initCause(cause);
        }
    }

    static class Start extends ExceptionInInitializerError {
        @Override
        public Throwable initCause(Throwable cause) {
            System.out.println("initCause " + cause);
            return null;
        }
    }

    static class Bad {
        static int value = 1 / Main.zero;
    }

    static class Nameless extends RuntimeException {
        @Override
        public String toString() {
            return null;
        }
    }

    static int zero;

    static void cause(Throwable of, Throwable cause) {
        try {
            System.out.println(of.initCause(cause) == of);
            System.out.println(of.getCause() == cause);
        } catch (IllegalStateException | IllegalArgumentException e) {
            System.out.println(e);
            System.out.println(e.getCause() == of);
        }
    }

    static void suppress(Throwable by, Throwable t) {
        try {
            by.addSuppressed(t);
        } catch (IllegalArgumentException | NullPointerException e) {
            System.out.println(e);
            System.out.println(e.getCause() == t);
        }
        System.out.println(by.getSuppressed().length);
    }

    public static void main(String[] args) {
        Error error = new Error("error");
        Exception e = new Exception("e");
        suppress(e, e);
        suppress(e, null);
        suppress(e, error);
        suppress(e, new Error("second"));
        suppress(e, error);
        Throwable[] all = e.getSuppressed();
        for (Throwable t : all) System.out.println(t);
        all[0] = null;
        System.out.println(e.getSuppressed()[0] == error);

        cause(new Exception("a", null), null);
        cause(new Exception("a", error), error);
        cause(new Exception("a"), error);
        cause(e, e);
        cause(e, null);
        cause(e, null);
        cause(new RuntimeException((Throwable) null), new Nameless());
        cause(new ExceptionInInitializerError(), null);
        cause(new ExceptionInInitializerError("text"), null);
        cause(new ExceptionInInitializerError(error), null);
        cause(new NoClassDefFoundError("text"), error);
        cause(new AssertionError(), error);
        cause(new AssertionError("text"), error);
        cause(new AssertionError(error), error);
        cause(new AssertionError('c'), error);
        try {
            System.out.println(1 / zero);
        } catch (ArithmeticException t) {
            cause(t, error);
            suppress(t, error);
        }
        // What the JVM makes for a class that cannot be initialized has a cause.
        for (int i = 0; i < 2; i++) {
            try {
                System.out.println(Bad.value);
            } catch (LinkageError t) {
                cause(t, null);
                if (i == 1) cause(t.getCause(), null);
                suppress(t, error);
            }
        }

        Plain closed = new Plain(false, false);
        suppress(closed, error);
        suppress(closed, null);
        suppress(closed, closed);
        cause(closed, error);
        suppress(new Plain(true, true), error);

        System.out.println(new Loud("text").getCause());
        System.out.println(new Loud(error).getCause());
        System.out.println(new Start().getCause());
        System.out.println(new AssertionError(1) + " " + new AssertionError(2L) + " " + new AssertionError(1.5f)
                + " " + new AssertionError(2.5) + " " + new AssertionError(true) + " " + new AssertionError('c'));
    }
}
