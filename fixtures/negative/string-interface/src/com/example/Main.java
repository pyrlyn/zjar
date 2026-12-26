package com.example;

/** The interfaces of String are not there. */
public final class Main {
    static int test(CharSequence s) {
        return s == null ? 1 : 0;
    }

    public static void main(String[] args) {
        System.out.println(test("a"));
    }
}
