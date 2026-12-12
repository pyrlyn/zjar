package com.example;

final class Util {
    private Util() {}

    static boolean isEven(int n) {
        return (n & 1) == 0;
    }

    static int square(int n) {
        return n * n;
    }

    static int factorial(int n) {
        return n <= 1 ? 1 : n * factorial(n - 1);
    }
}
