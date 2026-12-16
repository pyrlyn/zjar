package com.example;

// A zero long divisor several frames below main. Every frame above it is
// abandoned: none of the values after the recursive call is printed.
public class Main {
    static long down(long x, long y, int depth) {
        if (depth == 0) {
            return x / y;
        }
        long r = down(x, y, depth - 1);
        System.out.println(r);
        return r;
    }

    public static void main(String[] args) {
        System.out.println(down(Long.MIN_VALUE, -1L, 2));
        System.out.println(down(1L << 40, 0L, 3));
    }
}
