package com.example;

/** Reads a field of an object that a field does not hold. */
public final class Main {
    static class Inner {
        int value;
    }

    static class Outer {
        Inner inner;
    }

    static class Root {
        Outer outer = new Outer();
    }

    public static void main(String[] args) {
        Root root = new Root();
        System.out.println(root.outer.inner == null ? 1 : 0);
        System.out.println(root.outer.inner.value);
    }
}
