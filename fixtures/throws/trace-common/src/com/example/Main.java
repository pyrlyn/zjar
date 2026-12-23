package com.example;

/** Which frames of a cause are also in the trace above it. Several methods share a line, so only their names tell them apart. Two methods with one name are the same for Java. */
public class Main {
    static class Own extends RuntimeException {
        Own(String message, Throwable cause) {
            super(message, cause);
        }

        @Override
        public synchronized Throwable fillInStackTrace() {
            return super.fillInStackTrace();
        }
    }

    static class A { static void run(Throwable cause) { throw new IllegalStateException("a", cause); } } static class B { static void run(Throwable cause) { throw new Own("b", cause); } static void go(Throwable cause) { throw new Own("go", cause); } static void go(int which, Throwable cause) { throw new Own("other go", cause); } }

    static void again(int depth) { if (depth == 0) throw new IllegalArgumentException("deep"); try { again(depth - 1); } catch (IllegalArgumentException e) { throw new IllegalStateException("depth " + depth, e); } }

    static Throwable of(int which, Throwable cause) {
        try { if (which == 0) A.run(cause); else if (which == 1) B.run(cause); else if (which == 2) B.go(cause); else B.go(which, cause); return null; } catch (RuntimeException e) { return e; }
    }

    static Throwable depths() {
        try { again(2); return null; } catch (IllegalStateException e) { return e; }
    }

    public static void main(String[] args) {
        Throwable thrown = null; for (int i = 0; i < 7; i++) thrown = of(i % 4, i == 0 ? depths() : thrown);
        throw new RuntimeException("last", new RuntimeException("same place", thrown));
    }
}
