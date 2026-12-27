package com.example;

/** The report calls the methods of the exceptions. There is no handler in the program. */
public class Main {
    static class Failure extends RuntimeException {
        final int code;

        Failure(int code, Throwable cause) {
            super("code " + code, cause);
            this.code = code;
        }

        @Override
        public String getMessage() {
            System.out.println("getMessage " + code);
            return code == 0 ? null : super.getMessage() + "!";
        }
    }

    static class Named extends Failure {
        Named(int code, Throwable cause) {
            super(code, cause);
        }

        @Override
        public String toString() {
            // Comes before the line of the cause.
            System.err.print("(named)");
            return code == 5 ? null : "Named" + code;
        }
    }

    static class Hiding extends RuntimeException {
        final Throwable shown;

        Hiding(Throwable shown) {
            this.shown = shown;
        }

        @Override
        public String getLocalizedMessage() {
            return "hiding";
        }

        @Override
        public Throwable getCause() {
            return shown;
        }
    }

    public static void main(String[] args) {
        throw new Failure(1, new Hiding(new Named(4, new Named(5, new Failure(0, new Error("last"))))));
    }
}
