package com.example;

// A zero divisor is an exception like any other: a handler here or in a caller
// catches it (plan.md open question 1).
public class Main {
    static int div(int x, int y) {
        try {
            return x / y;
        } catch (ArithmeticException e) {
            return 0;
        }
    }

    static long rem(long x, long y) {
        return x % y;
    }

    static long caller(long x, long y) {
        try {
            return rem(x, y);
        } catch (RuntimeException e) {
            return -5;
        }
    }

    public static void main(String[] args) {
        System.out.println(div(7, 0));
        System.out.println(div(7, 2));
        System.out.println(div(Integer.MIN_VALUE, -1));
        System.out.println(caller(7, 0));
        System.out.println(caller(7, 4));
    }
}
