package com.example;

/** Each report of a suppressed exception ends before the next, and none was reported before. */
public class Main {
    static int left = 6;

    static class Failure extends RuntimeException {
        final int number = left;

        @Override
        public String getMessage() {
            return "number " + number;
        }

        @Override
        public Throwable getCause() {
            return --left % 2 == 1 ? new Failure() : null;
        }
    }

    public static void main(String[] args) {
        Error error = new Error();
        for (int i = 0; i < 3; i++) error.addSuppressed(new Failure());
        throw error;
    }
}
