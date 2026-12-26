package com.example;

// An exception holds its cause, so this one and the one in its field hold each
// other. exceptions/fields has the same classes without causes.
public class Main {
    static class Outer extends Exception {
        Inner inner;
    }

    static class Inner extends Exception {
        Inner(Throwable cause) {
            super(cause);
        }
    }

    public static void main(String[] args) {
        Outer outer = new Outer();
        outer.inner = new Inner(outer);
        System.out.println(outer.inner.getCause() == outer ? 1 : 2);
    }
}
