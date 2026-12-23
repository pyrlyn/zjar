package com.example;

/** A string is not an array of strings: both classes are in the library. */
public final class Main {
    static Object pick() {
        return "text";
    }

    public static void main(String[] args) {
        System.out.println(((String[]) pick()).length);
    }
}
