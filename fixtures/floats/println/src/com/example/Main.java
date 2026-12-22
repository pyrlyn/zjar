package com.example;

/**
 * println(float) prints what Float.toString of Java 17 returns, which is not
 * always the shortest decimal that reads back as the same value.
 */
public final class Main {
    private Main() {
    }

    static void both(float v) {
        System.out.println(v);
        System.out.println(-v);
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

    /** Powers of two, where the neighbours are not equally far away. */
    static void powers() {
        for (int i = -149; i <= 127; i += 1) {
            System.out.println(scaled(1, i));
        }
    }

    /** Powers of ten and what the rounding of each step leaves. */
    static void tens() {
        float up = 1.0f;
        float down = 1.0f;
        while (down > 0.0f) {
            System.out.println(up);
            System.out.println(down);
            up = up * 10.0f;
            down = down / 10.0f;
        }
    }

    /** Significands of every length over the whole range of exponents. */
    static void random(int count) {
        long state = 0x5eed17L;
        for (int i = 0; i < count; i++) {
            state = state * 6364136223846793005L + 1442695040888963407L;
            long bits = state >> 40;
            int exponent = (int) (state >>> 1 & 0xff) - 170;
            state = state * 6364136223846793005L + 1442695040888963407L;
            int drop = (int) (state >>> 58);
            System.out.println(scaled(bits, exponent));
            System.out.println(scaled(bits >> drop, 0));
            System.out.println(scaled(bits >> drop, 0) / 1000.0f);
        }
    }

    public static void main(String[] args) {
        both(0.0f);
        both(1.0f);
        both(0.1f);
        both(100.0f);
        both(3.1415927f);
        // The plain form ends at 0.001 and at 10000000.
        both(0.001f);
        both(9.999999E-4f);
        both(9999999.0f);
        both(1.0E7f);
        both(16777216.0f);
        both(1.0E10f);
        // At least two digits.
        both(Float.MIN_VALUE);
        both(2 * Float.MIN_VALUE);
        both(3 * Float.MIN_VALUE);
        both(Float.MIN_NORMAL);
        both(Float.MAX_VALUE);
        both(0x1p-44f);
        both(2.0E-3f);
        // Whole numbers below 2^63 lose only the digits beyond 24 bits.
        both(0x1p62f);
        both(0x1p63f);
        both(0x1.fffffep62f);
        both(1.23456794E17f);
        both(8.41E21f);
        // The last digit is not the nearest one.
        both(9.5864114E24f);
        both(9.6546793E24f);
        both(3.8871776E25f);
        both(Float.POSITIVE_INFINITY);
        both(Float.NaN);

        powers();
        tens();
        random(300);
    }
}
