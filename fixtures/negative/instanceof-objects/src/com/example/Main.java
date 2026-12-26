package com.example;

/** `instanceof` with an array of objects. */
public final class Main {
    static int test(Object o) {
        return o instanceof Main[] ? 1 : 0;
    }

    public static void main(String[] args) {
        System.out.println(test(new Main()));
    }
}
