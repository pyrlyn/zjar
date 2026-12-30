package com.example;

/** `instanceof` with an array of a class that is not in the JAR. */
public final class Main {
    static int test(Object o) {
        return o instanceof ModuleLayer[] ? 1 : 0;
    }

    public static void main(String[] args) {
        System.out.println(test(new Main()));
    }
}
