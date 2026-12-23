package com.example;

/** Exceptions with their own `getMessage`, `getCause`, `toString` and `fillInStackTrace`. */
public final class Main {
    static class Failure extends RuntimeException {
        final int code;
        int filled;

        Failure(int code) {
            super("code");
            this.code = code;
        }

        Failure(Throwable cause) {
            super(cause);
            code = -1;
        }

        @Override
        public String getMessage() {
            return code == 0 ? null : super.getMessage() + " " + code;
        }

        @Override
        public Throwable fillInStackTrace() {
            // Runs before the message and the fields are there.
            System.out.println("fill " + super.getMessage() + " " + getMessage() + " " + code + " " + filled);
            filled++;
            return super.fillInStackTrace();
        }
    }

    static class Local extends Failure {
        Local() {
            super(7);
        }

        @Override
        public String getLocalizedMessage() {
            return "local";
        }
    }

    static class Text extends Exception {
        final String text;

        Text(String text) {
            this.text = text;
        }

        @Override
        public String toString() {
            if (text != null && text.isEmpty()) throw new Failure(8);
            return text;
        }

        @Override
        public Failure getCause() {
            return new Failure(9);
        }

        @Override
        public Throwable fillInStackTrace() {
            return null;
        }
    }

    static void show(Throwable t) {
        System.out.println(t);
        System.out.println(t.getMessage());
        System.out.println(t.getLocalizedMessage());
        System.out.println(t.getCause());
        System.out.println("text " + t);
    }

    public static void main(String[] args) {
        Failure failure = new Failure(0);
        System.out.println(failure.filled);
        show(failure);
        show(new Failure(3));
        show(new Local());
        show(new Text("a text"));
        show(new Text(null));
        // The message is what `toString` of the cause returns.
        show(new RuntimeException(new Text("inner")));
        show(new Exception(new Text(null)));
        show(new Failure(new Local()));
        show(new AssertionError(new Failure(4)));
        try {
            throw new Error(new Text(""));
        } catch (Failure e) {
            show(e);
        }
        try {
            throw new Local();
        } catch (RuntimeException e) {
            System.out.println(e.getLocalizedMessage() + e.getMessage());
            System.out.println(e.fillInStackTrace() == e);
        }
        Throwable plain = new IllegalStateException("plain");
        System.out.println(plain.fillInStackTrace() == plain);
    }
}
