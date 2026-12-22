package com.example;

/**
 * float remainder: exact, with the sign of the dividend, and never an
 * exception. Operands are arguments, so javac cannot compute the results.
 */
public final class Main {
    private Main() {
    }

    /**
     * Prints a float exactly, as a whole number and a power of two, because
     * println(float) is outside the subset. Every bit of the result counts.
     */
    static void show(float v) {
        if (v != v) {
            System.out.println(0);
            System.out.println(9998);
            return;
        }
        if (v == 0.0f) {
            System.out.println(0);
            System.out.println(1.0f / v > 0.0f ? 1 : -1);
            return;
        }
        if (v - v != 0.0f) {
            System.out.println(v > 0.0f ? 1 : -1);
            System.out.println(9999);
            return;
        }
        int exponent = 0;
        while (v >= 0x1p63f || v < -0x1p63f) {
            v = v / 2.0f;
            exponent++;
        }
        while ((float) (long) v != v) {
            v = v * 2.0f;
            exponent--;
        }
        System.out.println((long) v);
        System.out.println(exponent);
    }

    static float remainder(float a, float b) {
        return a % b;
    }

    /** All four combinations of signs. */
    static void signs(float a, float b) {
        show(remainder(a, b));
        show(remainder(-a, b));
        show(remainder(a, -b));
        show(remainder(-a, -b));
    }

    /** LLVM can replace the call for a divisor that it knows to be a power of two. */
    static void powers(float v, int n) {
        show(v % 1.0f);
        show(v % 8.0f);
        show(v % -2.0f);
        show(v % 0.5f);
        show(v % 0x1p100f);
        show(v % 0x1p-100f);
        show(v % (1 << n));
    }

    static float wrap(float v) {
        return v % 360.0f;
    }

    /** Compound assignment converts to float and back. */
    static int compound(int n) {
        n %= 2.5f;
        return n;
    }

    static float scaled(long bits, int exponent) {
        float v = bits;
        for (; exponent > 0; exponent--) {
            v = v * 2.0f;
        }
        for (; exponent < 0; exponent++) {
            v = v / 2.0f;
        }
        return v;
    }

    /** Operands that LLVM cannot compute, over the whole range of exponents. */
    static void random(int count) {
        long state = 0x5eed17L;
        for (int i = 0; i < count; i++) {
            state = state * 6364136223846793005L + 1442695040888963407L;
            float a = scaled(state >> 40, (int) (state >>> 7 & 0xff) - 170);
            state = state * 6364136223846793005L + 1442695040888963407L;
            float b = scaled(state >> 40, (int) (state >>> 7 & 0xff) - 170);
            show(remainder(a, b));
            show(remainder(b, a));
            if ((i & 7) == 0) {
                powers(a, i >> 3);
            }
        }
    }

    public static void main(String[] args) {
        signs(7.0f, 2.5f);
        signs(6.0f, 3.0f);
        signs(2.5f, 7.0f);
        // The IEEE 754 remainder would be -1.
        signs(5.0f, 3.0f);
        signs(0.1f, 0.01f);
        signs(1.0f, 0.1f);
        // The quotient does not fit any integer or float; the remainder is still exact.
        signs(Float.MAX_VALUE, 3.0f);
        signs(Float.MAX_VALUE, Float.MIN_VALUE);
        signs(1e38f, 1e-38f);
        signs(Float.MIN_NORMAL, 3.0f * Float.MIN_VALUE);
        signs(Float.MIN_VALUE, Float.MAX_VALUE);
        signs(Float.MIN_VALUE, Float.MIN_VALUE);
        // A zero dividend keeps its sign; a zero divisor gives NaN and does not throw.
        signs(0.0f, 5.0f);
        signs(5.0f, 0.0f);
        signs(0.0f, 0.0f);
        signs(5.0f, Float.POSITIVE_INFINITY);
        signs(0.0f, Float.POSITIVE_INFINITY);
        signs(Float.POSITIVE_INFINITY, 5.0f);
        signs(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY);
        signs(Float.NaN, 5.0f);
        signs(5.0f, Float.NaN);

        powers(0.0f, 0);
        powers(-0.0f, 3);
        powers(-8.0f, 3);
        powers(13.75f, 2);
        powers(-13.75f, 31);
        powers(Float.MAX_VALUE, 30);
        powers(-Float.MIN_VALUE, 1);
        powers(3.0f * Float.MIN_VALUE, 1);
        powers(Float.POSITIVE_INFINITY, 4);
        powers(Float.NaN, 5);

        show(wrap(725.0f));
        show(wrap(-725.5f));
        System.out.println(compound(9));
        System.out.println(compound(-9));
        random(256);
    }
}
