package com.example;

/** The runtime makes the error that has the exception as its cause. The exception then refers to that error. */
public final class Main {
    static final class Broken extends RuntimeException {
        Object seen;
    }

    static final class Failing {
        static final int VALUE = value();

        static int value() {
            throw new Broken();
        }
    }

    public static void main(String[] args) {
        try {
            System.out.println(Failing.VALUE);
        } catch (ExceptionInInitializerError e) {
            Broken broken = (Broken) e.getCause();
            broken.seen = e;
            System.out.println(((Throwable) broken.seen).getCause() == broken);
        }
    }
}
