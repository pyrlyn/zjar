package com.example;

// zjar refuses exception handlers, so a division it compiles can never be
// inside a try block. That is why an ArithmeticException in a compiled
// program is always uncaught (plan.md open question 1).
public class Main {
    static int div(int x, int y) {
        try {
            return x / y;
        } catch (ArithmeticException e) {
            return 0;
        }
    }

    public static void main(String[] args) {
        System.out.println(div(7, 0));
    }
}
