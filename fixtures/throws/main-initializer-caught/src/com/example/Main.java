package com.example;

// The initializer of the main class fails, in a program with a handler.
public class Main {
    static int value = half(4) + half(0);

    static int half(int n) {
        try {
            return n / n;
        } catch (IllegalStateException e) {
            return 0;
        }
    }

    public static void main(String[] args) {
        System.out.println(value);
    }
}
