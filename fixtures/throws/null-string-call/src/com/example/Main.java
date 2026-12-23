package com.example;

/** The message has the short name of String. */
public final class Main {
    String join(String a, Object b, String[] c) {
        return a;
    }

    static Main none(String s) {
        return null;
    }

    public static void main(String[] args) {
        System.out.println(none("a").join("b", "c", args));
    }
}
