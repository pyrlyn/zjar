package com.example;

/** Exceptions can hold each other without any field of the program. Java frees them. */
public class Main {
    public static void main(String[] args) {
        RuntimeException one = new RuntimeException();
        Error two = new Error();
        one.addSuppressed(two);
        two.initCause(one);
        System.out.println(two.getCause() == one);
    }
}
