package com.example;

/** Each cause is a new object that nothing else holds, so none was reported before. */
public class Main {
    static int left = 6;

    static class Failure extends RuntimeException {
        final int number = left;

        // Without a trace, whose "... 4 more" counts methods of java.base too.
        Failure() {
            super(null, null, true, false);
        }

        @Override
        public String getMessage() {
            return "number " + number;
        }

        @Override
        public Throwable getCause() {
            return --left > 0 ? new Failure() : null;
        }
    }

    public static void main(String[] args) {
        throw new Failure();
    }
}
