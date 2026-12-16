package com.example;

// A long divisor that is zero only in its low 32 bits passes; the next one,
// computed as the difference of two equal values, is zero and throws.
public class Main {
    static long rem(long x, long y) {
        return x % y;
    }

    public static void main(String[] args) {
        System.out.println(rem(Long.MIN_VALUE, -1L));
        System.out.println(rem(-7L, 1L << 32));
        long a = 1L << 32;
        System.out.println(rem(-7L, a - (1L << 32)));
        System.out.println(99L);
    }
}
