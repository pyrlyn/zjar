package com.example;

/**
 * double remainder: exact, with the sign of the dividend, and never an
 * exception. Operands are arguments, so javac cannot compute the results.
 */
public final class Main {
    private Main() {
    }

    /**
     * Prints a double exactly, as a whole number and a power of two, because
     * println(double) is outside the subset. Every bit of the result counts.
     */
    static void show(double v) {
        if (v != v) {
            System.out.println(0);
            System.out.println(9998);
            return;
        }
        if (v == 0.0) {
            System.out.println(0);
            System.out.println(1.0 / v > 0.0 ? 1 : -1);
            return;
        }
        if (v - v != 0.0) {
            System.out.println(v > 0.0 ? 1 : -1);
            System.out.println(9999);
            return;
        }
        int exponent = 0;
        while (v >= 0x1p63 || v < -0x1p63) {
            v = v / 2.0;
            exponent++;
        }
        while ((double) (long) v != v) {
            v = v * 2.0;
            exponent--;
        }
        System.out.println((long) v);
        System.out.println(exponent);
    }

    static double remainder(double a, double b) {
        return a % b;
    }

    /** All four combinations of signs. */
    static void signs(double a, double b) {
        show(remainder(a, b));
        show(remainder(-a, b));
        show(remainder(a, -b));
        show(remainder(-a, -b));
    }

    /** LLVM can replace the call for a divisor that it knows to be a power of two. */
    static void powers(double v, int n) {
        show(v % 1.0);
        show(v % 8.0);
        show(v % -2.0);
        show(v % 0.5);
        show(v % 0x1p1000);
        show(v % 0x1p-1000);
        show(v % (1 << n));
    }

    static double wrap(double v) {
        return v % 360.0;
    }

    /** Compound assignment converts to double and back. */
    static int compound(int n) {
        n %= 2.5;
        return n;
    }

    static double scaled(long bits, int exponent) {
        double v = bits;
        for (; exponent > 0; exponent--) {
            v = v * 2.0;
        }
        for (; exponent < 0; exponent++) {
            v = v / 2.0;
        }
        return v;
    }

    /** Operands that LLVM cannot compute, over the whole range of exponents. */
    static void random(int count) {
        long state = 0x5eed17L;
        for (int i = 0; i < count; i++) {
            state = state * 6364136223846793005L + 1442695040888963407L;
            double a = scaled(state >> 11, (int) (state >>> 7 & 0x7ff) - 1070);
            state = state * 6364136223846793005L + 1442695040888963407L;
            double b = scaled(state >> 11, (int) (state >>> 7 & 0x7ff) - 1070);
            show(remainder(a, b));
            show(remainder(b, a));
            if ((i & 7) == 0) {
                powers(a, i >> 3);
            }
        }
    }

    public static void main(String[] args) {
        signs(7.0, 2.5);
        signs(6.0, 3.0);
        signs(2.5, 7.0);
        // The IEEE 754 remainder would be -1.
        signs(5.0, 3.0);
        signs(0.1, 0.01);
        signs(1.0, 0.1);
        // The quotient does not fit any integer or double; the remainder is still exact.
        signs(Double.MAX_VALUE, 3.0);
        signs(Double.MAX_VALUE, Double.MIN_VALUE);
        signs(1e300, 1e-300);
        signs(Double.MIN_NORMAL, 3.0 * Double.MIN_VALUE);
        signs(Double.MIN_VALUE, Double.MAX_VALUE);
        signs(Double.MIN_VALUE, Double.MIN_VALUE);
        // A zero dividend keeps its sign; a zero divisor gives NaN and does not throw.
        signs(0.0, 5.0);
        signs(5.0, 0.0);
        signs(0.0, 0.0);
        signs(5.0, Double.POSITIVE_INFINITY);
        signs(0.0, Double.POSITIVE_INFINITY);
        signs(Double.POSITIVE_INFINITY, 5.0);
        signs(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
        signs(Double.NaN, 5.0);
        signs(5.0, Double.NaN);

        powers(0.0, 0);
        powers(-0.0, 3);
        powers(-8.0, 3);
        powers(13.75, 2);
        powers(-13.75, 31);
        powers(Double.MAX_VALUE, 30);
        powers(-Double.MIN_VALUE, 1);
        powers(3.0 * Double.MIN_VALUE, 1);
        powers(Double.POSITIVE_INFINITY, 4);
        powers(Double.NaN, 5);

        show(wrap(725.0));
        show(wrap(-725.5));
        System.out.println(compound(9));
        System.out.println(compound(-9));
        random(256);
    }
}
