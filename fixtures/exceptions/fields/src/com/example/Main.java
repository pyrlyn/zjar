package com.example;

// negative/cause-cycle has the same classes with a cause.
public class Main {
    static class Outer extends Exception {
        Inner inner;

        Outer(String message) {
            super(message);
        }
    }

    static class Inner extends Exception {
        Inner(String message) {
            super(message);
        }
    }

    static void fail(int depth) throws Outer {
        Outer outer = new Outer("outer");
        try {
            if (depth == 0) throw new Inner("inner".concat("!"));
            fail(depth - 1);
        } catch (Inner e) {
            outer.inner = e;
        } catch (Outer e) {
            outer.inner = e.inner;
        }
        throw outer;
    }

    public static void main(String[] args) {
        for (int i = 0; i < 3; i++) {
            try {
                fail(i);
            } catch (Outer e) {
                System.out.println(e.toString().concat(" ").concat(e.inner.getMessage()));
                System.out.println(e.getCause() == null ? 1 : 2);
            }
        }
    }
}
