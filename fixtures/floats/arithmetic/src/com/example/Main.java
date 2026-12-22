package com.example;

/**
 * float locals, arguments, results, arithmetic, comparisons and conversions.
 * Operands are arguments, so javac cannot compute the results.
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

    static float add(float a, float b) {
        return a + b;
    }

    static float subtract(float a, float b) {
        return a - b;
    }

    static float multiply(float a, float b) {
        return a * b;
    }

    static float divide(float a, float b) {
        float quotient = a / b;
        return quotient;
    }

    static float negate(float v) {
        return -v;
    }

    static float ofInt(int v) {
        return v;
    }

    static float ofLong(long v) {
        return v;
    }

    static float ofDouble(double v) {
        return (float) v;
    }

    static int toInt(float v) {
        return (int) v;
    }

    static long toLong(float v) {
        return (long) v;
    }

    static double toDouble(float v) {
        return v;
    }

    static void arithmetic(float a, float b) {
        show(add(a, b));
        show(subtract(a, b));
        show(subtract(b, a));
        show(multiply(a, b));
        show(divide(a, b));
        show(negate(a));
    }

    static void convert(float v) {
        System.out.println(toInt(v));
        System.out.println(toLong(v));
        System.out.println((byte) v);
        System.out.println((int) (char) v);
    }

    /** One bit for each comparison that holds. A NaN operand leaves only the last one. */
    static int compare(float a, float b) {
        int r = 0;
        if (a < b) {
            r |= 1;
        }
        if (a <= b) {
            r |= 2;
        }
        if (a > b) {
            r |= 4;
        }
        if (a >= b) {
            r |= 8;
        }
        if (a == b) {
            r |= 16;
        }
        if (a != b) {
            r |= 32;
        }
        return r;
    }

    /** The same for the double a float widens to, which must be exact. */
    static int widened(float v, double expected) {
        double d = toDouble(v);
        if (d != d) {
            return expected != expected ? 64 : 0;
        }
        if (d == 0.0 && expected == 0.0) {
            return 1.0 / d == 1.0 / expected ? 16 : 0;
        }
        int r = 0;
        if (d < expected) {
            r |= 1;
        }
        if (d > expected) {
            r |= 4;
        }
        if (d == expected) {
            r |= 16;
        }
        return r;
    }

    static void pair(float a, float b) {
        System.out.println(Ops.rawFcmpl(a, b));
        System.out.println(Ops.rawFcmpg(a, b));
        System.out.println(compare(a, b));
        System.out.println(compare(b, a));
    }

    /** Runs through every subnormal exponent, so flushing them to zero changes the count. */
    static int halvings(float v) {
        int n = 0;
        while (v > 0.0f) {
            v = v / 2.0f;
            n++;
        }
        return n;
    }

    /** Java rounds the product before the addition; a fused operation does not. */
    static float multiplyAdd(float a, float b, float c) {
        return a * b + c;
    }

    static float multiplySubtract(float a, float b, float c) {
        return c - a * b;
    }

    /** Enough steps that LLVM cannot compute the sum itself, which would hide a fused operation. */
    static float residue(int n) {
        float sum = 0.0f;
        for (int i = 1; i <= n; i++) {
            float x = i * 0x1p-23f;
            sum = sum + multiplyAdd(1.0f + x, 1.0f - x, -1.0f);
            sum = sum + 2.0f * multiplySubtract(1.0f + x, 1.0f - x, 1.0f);
        }
        return sum;
    }

    /** Only equal to a when the additions are not reordered. */
    static float there(float a, float b) {
        return a + b - b;
    }

    /** Each step is rounded to a float; in double the result would differ. */
    static float squareRoot(float v) {
        float x = v;
        for (int i = 0; i < 40; i++) {
            x = 0.5f * (x + v / x);
        }
        return x;
    }

    /** Compound assignment converts to float and back. */
    static int grow(int n) {
        int size = 10;
        for (int i = 0; i < n; i++) {
            size *= 1.5f;
        }
        long total = size;
        total += 0.75f;
        return (int) total;
    }

    /** A float is on the stack where the two arms meet. */
    static float select(int which, float a, long between, float b) {
        return which > between ? a : b;
    }

    /** The slots of finished blocks are used again with another type. */
    static float slots(int n, float v) {
        for (int i = 0; i < n; i++) {
            if ((i & 1) == 0) {
                int k = i;
                if (k > 1) {
                    v = v / 4.0f;
                }
            } else {
                float half = v / 2.0f;
                v = half;
            }
        }
        return v;
    }

    // Slots 0 and 1, then 2 and 3, so that all compact loads and stores run.
    static float low(float a, float b) {
        a = a / b;
        b = b / a;
        return a / b;
    }

    static float high(int n, int m, float a, float b) {
        a = a / b;
        b = b / a;
        return n > m ? a : b;
    }

    static float far(int n, int m, int o, int p, float v) {
        float half = v / 2.0f;
        return half * v;
    }

    static float wide(float v) {
        long l0, l1, l2, l3, l4, l5, l6, l7, l8, l9, l10, l11, l12, l13, l14, l15;
        long m0, m1, m2, m3, m4, m5, m6, m7, m8, m9, m10, m11, m12, m13, m14, m15;
        long n0, n1, n2, n3, n4, n5, n6, n7, n8, n9, n10, n11, n12, n13, n14, n15;
        long o0, o1, o2, o3, o4, o5, o6, o7, o8, o9, o10, o11, o12, o13, o14, o15;
        long p0, p1, p2, p3, p4, p5, p6, p7, p8, p9, p10, p11, p12, p13, p14, p15;
        long q0, q1, q2, q3, q4, q5, q6, q7, q8, q9, q10, q11, q12, q13, q14, q15;
        long r0, r1, r2, r3, r4, r5, r6, r7, r8, r9, r10, r11, r12, r13, r14, r15;
        long s0, s1, s2, s3, s4, s5, s6, s7, s8, s9, s10, s11, s12, s13;
        float last = v / 2.0f;
        int gap0, gap1;
        float past = last / 2.0f;
        return last / past;
    }

    static void stack(float v) {
        float a;
        float b;
        a = b = v / 3.0f;
        System.out.println(compare(a, b));
        // The result is not used.
        divide(v, a);
        System.out.println(compare(a, v));
    }

    public static void main(String[] args) {
        arithmetic(0.1f, 0.2f);
        arithmetic(0.0f, 0.0f);
        arithmetic(-0.0f, 0.0f);
        arithmetic(-0.0f, -0.0f);
        arithmetic(1e8f, 1.0f);
        arithmetic(16777216.0f, 1.0f);
        arithmetic(-123.456f, 789.0123f);
        arithmetic(1.0f, 3.0f);
        arithmetic(Float.MAX_VALUE, Float.MAX_VALUE);
        arithmetic(Float.MIN_NORMAL, Float.MIN_VALUE);
        arithmetic(Float.MIN_VALUE, -0.5f);
        // Halfway between the smallest subnormal and zero: ties go to even.
        arithmetic(Float.MIN_VALUE, 2.0f);
        arithmetic(1e-30f, 1e-20f);
        arithmetic(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY);
        arithmetic(Float.NEGATIVE_INFINITY, 0.0f);
        arithmetic(1.0f, -0.0f);
        arithmetic(Float.NaN, 1.0f);

        pair(1.0f, 2.0f);
        pair(2.0f, 2.0f);
        pair(2.0f, 1.0f);
        pair(-0.0f, 0.0f);
        pair(Float.NaN, 1.0f);
        pair(Float.NaN, Float.NaN);
        pair(Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY);
        pair(Float.MIN_VALUE, 0.0f);
        // Equal as floats, different as doubles.
        pair(16777216.0f, 16777217.0f);

        show(multiplyAdd(1.0f + 0x1p-13f, 1.0f - 0x1p-13f, -1.0f));
        show(multiplySubtract(1.0f + 0x1p-13f, 1.0f - 0x1p-13f, 1.0f));
        show(residue(1000));
        show(there(1.0f, 1e8f));
        show(squareRoot(2.0f));
        show(squareRoot(1e30f));
        System.out.println(grow(0));
        System.out.println(grow(20));
        System.out.println(halvings(1.0f));
        System.out.println(halvings(Float.MAX_VALUE));
        System.out.println(halvings(Float.NaN));
        System.out.println(halvings(-1.0f));

        show(ofInt(0));
        show(ofInt(-1));
        // The first int that a float cannot hold, and both ties around it.
        show(ofInt(16777217));
        show(ofInt(16777219));
        show(ofInt(Integer.MIN_VALUE));
        show(ofInt(Integer.MAX_VALUE));
        show(ofLong(0L));
        show(ofLong(-16777217L));
        // Rounding to a double first would give 2^53.
        show(ofLong(9007199791611905L));
        show(ofLong(Long.MAX_VALUE));
        show(ofLong(Long.MIN_VALUE));
        show(ofDouble(0.1));
        show(ofDouble(-0.0));
        // Ties: to the even neighbour below, then above.
        show(ofDouble(1.0 + 0x1p-24));
        show(ofDouble(1.0 + 0x3p-24));
        show(ofDouble(16777217.0));
        show(ofDouble(1e40));
        show(ofDouble(-1e40));
        show(ofDouble(1e-46));
        show(ofDouble(0x1p-150));
        show(ofDouble(Double.MIN_VALUE));
        show(ofDouble(Double.MAX_VALUE));
        show(ofDouble(Double.NaN));
        show(ofDouble(Double.NEGATIVE_INFINITY));

        System.out.println(widened(0.1f, 0.10000000149011612));
        System.out.println(widened(0.1f, 0.1));
        System.out.println(widened(Float.MIN_VALUE, 0x1p-149));
        System.out.println(widened(Float.MAX_VALUE, 0x1.fffffep127));
        System.out.println(widened(-0.0f, -0.0));
        System.out.println(widened(-0.0f, 0.0));
        System.out.println(widened(Float.NaN, Double.NaN));
        System.out.println(widened(Float.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY));

        convert(0.0f);
        convert(-0.0f);
        convert(0.99999994f);
        convert(-1.5f);
        convert(Float.NaN);
        convert(Float.POSITIVE_INFINITY);
        convert(Float.NEGATIVE_INFINITY);
        convert(2147483520.0f);
        convert(2147483648.0f);
        convert(-2147483648.0f);
        convert(-2147483904.0f);
        convert(9223371487098961920.0f);
        convert(9223372036854775808.0f);
        convert(-9223372036854775808.0f);
        convert(-9223373136366403584.0f);
        convert(4294967808.0f);
        convert(Float.MIN_VALUE);
        convert(Float.MAX_VALUE);

        show(select(1, -0.0f, 0L, 1.0f));
        show(select(0, 1.0f, 0L, -0.0f));
        show(slots(0, 64.0f));
        show(slots(6, 64.0f));
        show(low(6.0f, 4.0f));
        show(high(1, 0, 6.0f, 4.0f));
        show(high(0, 0, 6.0f, 4.0f));
        show(far(0, 0, 0, 0, 3.0f));
        show(wide(5.0f));
        stack(10.0f);
    }
}
