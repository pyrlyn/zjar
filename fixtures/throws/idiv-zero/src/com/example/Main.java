package com.example;

// A zero int divisor in a called method. Nothing catches the
// ArithmeticException, so the program stops after printing 3.
public class Main {
    static int div(int x, int y) {
        return x / y;
    }

    public static void main(String[] args) {
        System.out.println(div(7, 2));
        System.out.println(div(7, 0));
        System.out.println(99);
    }
}
