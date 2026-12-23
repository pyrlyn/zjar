package com.example;

/** String has more interfaces in Java than here. */
public final class Main {
    static int test(java.io.Serializable s) {
        return s == null ? 1 : 0;
    }

    public static void main(String[] args) {
        System.out.println(test("a"));
    }
}
