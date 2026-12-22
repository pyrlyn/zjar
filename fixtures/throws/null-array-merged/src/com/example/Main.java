package com.example;

// Java does not say which of two arrays was null.
public final class Main {
    static char pick(int n, char[] a, char[] b) {
        return (n > 0 ? a : b)[0];
    }

    public static void main(String[] args) {
        System.out.println((int) pick(1, new char[] {'x'}, null));
        System.out.println((int) pick(0, new char[] {'x'}, null));
    }
}
