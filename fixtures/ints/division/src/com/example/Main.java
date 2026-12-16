package com.example;

// Java division and remainder without a zero divisor: the quotient rounds
// toward zero, a nonzero remainder has the sign of the dividend, and
// MIN_VALUE / -1 and MIN_VALUE % -1 return MIN_VALUE and 0 without throwing.
// The operands reach the instruction as parameters and as plain locals, so
// javac folds nothing.
public class Main {
    static int idiv(int x, int y) {
        return x / y;
    }

    static int irem(int x, int y) {
        return x % y;
    }

    static long ldiv(long x, long y) {
        return x / y;
    }

    static long lrem(long x, long y) {
        return x % y;
    }

    static void ints(int x, int y) {
        System.out.println(idiv(x, y));
        System.out.println(irem(x, y));
    }

    static void longs(long x, long y) {
        System.out.println(ldiv(x, y));
        System.out.println(lrem(x, y));
    }

    public static void main(String[] args) {
        int min = Integer.MIN_VALUE;
        int minusOne = -1;
        System.out.println(min / minusOne);
        System.out.println(min % minusOne);
        long lmin = Long.MIN_VALUE;
        long lminusOne = -1L;
        System.out.println(lmin / lminusOne);
        System.out.println(lmin % lminusOne);

        ints(Integer.MIN_VALUE, -1);
        ints(Integer.MIN_VALUE, 1);
        ints(Integer.MIN_VALUE, Integer.MAX_VALUE);
        ints(Integer.MIN_VALUE, Integer.MIN_VALUE);
        ints(Integer.MAX_VALUE, -1);
        ints(Integer.MAX_VALUE, Integer.MIN_VALUE);
        ints(7, 2);
        ints(-7, 2);
        ints(7, -2);
        ints(-7, -2);
        ints(0, -5);
        ints(-1, 3);

        longs(Long.MIN_VALUE, -1L);
        longs(Long.MIN_VALUE, 1L);
        longs(Long.MIN_VALUE, Long.MAX_VALUE);
        longs(Long.MIN_VALUE, Long.MIN_VALUE);
        longs(Long.MAX_VALUE, -1L);
        longs(Long.MAX_VALUE, Long.MIN_VALUE);
        longs(7L, 2L);
        longs(-7L, 2L);
        longs(7L, -2L);
        longs(-7L, -2L);
        longs(0L, -5L);
        longs(-1L, 3L);
        // The divisor and the dividend need more than 32 bits.
        longs(-(1L << 40) - 3, 1L << 33);
        longs(Long.MIN_VALUE, (long) Integer.MIN_VALUE);
    }
}
