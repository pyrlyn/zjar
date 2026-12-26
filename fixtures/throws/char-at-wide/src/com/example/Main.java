package com.example;

// Java has another message for a string with a character above U+00FF.
public class Main {
    public static void main(String[] args) {
        System.out.println((int) "a\u0100".charAt(-1));
    }
}
