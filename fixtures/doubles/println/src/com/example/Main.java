package com.example;

/**
 * println(double) prints what Double.toString of Java 17 returns, which is not
 * always the shortest decimal that reads back as the same value.
 */
public final class Main {
    private Main() {
    }

    static void both(double v) {
        System.out.println(v);
        System.out.println(-v);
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

    /** Powers of two, where the neighbours are not equally far away. */
    static void powers() {
        for (int i = -1074; i <= 1023; i += 9) {
            System.out.println(scaled(1, i));
        }
    }

    /** Powers of ten and what the rounding of each step leaves. */
    static void tens() {
        double up = 1.0;
        double down = 1.0;
        while (down > 0.0) {
            System.out.println(up);
            System.out.println(down);
            up = up * 10.0;
            down = down / 10.0;
        }
    }

    /** Significands of every length over the whole range of exponents. */
    static void random(int count) {
        long state = 0x5eed17L;
        for (int i = 0; i < count; i++) {
            state = state * 6364136223846793005L + 1442695040888963407L;
            long bits = state >> 11;
            int exponent = (int) (state >>> 1 & 0x7ff) - 1100;
            state = state * 6364136223846793005L + 1442695040888963407L;
            int drop = (int) (state >>> 58);
            System.out.println(scaled(bits, exponent));
            System.out.println(scaled(bits >> drop, 0));
            System.out.println(scaled(bits >> drop, 0) / 1000.0);
        }
    }

    public static void main(String[] args) {
        both(0.0);
        both(1.0);
        both(0.1);
        both(100.0);
        both(123456.789);
        // The plain form ends at 0.001 and at 10000000.
        both(0.001);
        both(9.999999999999998E-4);
        both(9999999.999999998);
        both(1.0E7);
        both(12345678.0);
        // Java 17 prints 9.999999999999999E22 and 1.9999999999999998E23 for these.
        both(1.0E23);
        both(2.0E23);
        // At least two digits, except when the value rounds up to a power of ten.
        both(Double.MIN_VALUE);
        both(2 * Double.MIN_VALUE);
        both(3 * Double.MIN_VALUE);
        both(Double.MIN_NORMAL);
        both(Double.MAX_VALUE);
        // One digit more than needed.
        both(0x1p-44);
        // The short decimal is half way to the next value and is not taken.
        both(9.5E21);
        both(9.7E21);
        // Whole numbers below 2^63 lose only the digits beyond 53 bits.
        both(0x1p63);
        both(0x1.123456789abcdp60);
        both(0x1.fffffffffffffp62);
        both(123456789012345678.0);
        // The nearest 17 digits end in 3.
        both(1.9554714808759282E25);
        both(2.2000000000000004E25);
        both(Double.POSITIVE_INFINITY);
        both(Double.NaN);

        powers();
        tens();
        random(300);
    }
}
