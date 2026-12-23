package com.example;

/** `initCause` can make a circle of causes. */
public class Main {
    public static void main(String[] args) {
        RuntimeException one = new RuntimeException("one");
        one.initCause(new Error("two", new Error("three", one)));
        throw one;
    }
}
