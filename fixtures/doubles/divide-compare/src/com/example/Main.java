package com.example;

/**
 * double locals, arguments, results, division and comparisons. Every result is
 * observed as an int, because println(double) is outside the subset. Operands
 * reach the division as arguments, so javac cannot compute it.
 */
public final class Main {
    private Main() {
    }

    static double divide(double a, double b) {
        double quotient = a / b;
        return quotient;
    }

    /** One bit for each comparison that holds. A NaN operand leaves only the last one. */
    static int compare(double a, double b) {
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

    /** The zeros are equal to each other; only dividing by them tells the sign. */
    static int kind(double v) {
        if (v != v) {
            return 0;
        }
        if (v < 0.0) {
            return 1;
        }
        if (v > 0.0) {
            return 2;
        }
        return 1.0 / v < 0.0 ? 3 : 4;
    }

    /** Runs through every subnormal exponent, so flushing them to zero changes the count. */
    static int halvings(double v) {
        int n = 0;
        while (v > 0.0) {
            v = v / 2.0;
            n++;
        }
        return n;
    }

    /** A double is on the stack where the two arms meet. */
    static double select(int which, double a, long between, double b) {
        return which > between ? a : b;
    }

    /** The slots of finished blocks are used again with another type. */
    static double slots(int n, double v) {
        for (int i = 0; i < n; i++) {
            if ((i & 1) == 0) {
                long k = i;
                if (k > 1L) {
                    v = v / 4.0;
                }
            } else {
                double half = v / 2.0;
                v = half;
            }
        }
        return v;
    }

    // One method for each parity, so that all compact loads and stores run.
    static double even(double a, double b) {
        a = a / b;
        b = b / a;
        return a / b;
    }

    static double odd(int n, double a, double b) {
        a = a / b;
        b = b / a;
        return n > 0 ? a : b;
    }

    static double wide(double v) {
        long l0, l1, l2, l3, l4, l5, l6, l7, l8, l9, l10, l11, l12, l13, l14, l15;
        long m0, m1, m2, m3, m4, m5, m6, m7, m8, m9, m10, m11, m12, m13, m14, m15;
        long n0, n1, n2, n3, n4, n5, n6, n7, n8, n9, n10, n11, n12, n13, n14, n15;
        long o0, o1, o2, o3, o4, o5, o6, o7, o8, o9, o10, o11, o12, o13, o14, o15;
        long p0, p1, p2, p3, p4, p5, p6, p7, p8, p9, p10, p11, p12, p13, p14, p15;
        long q0, q1, q2, q3, q4, q5, q6, q7, q8, q9, q10, q11, q12, q13, q14, q15;
        long r0, r1, r2, r3, r4, r5, r6, r7, r8, r9, r10, r11, r12, r13, r14, r15;
        long s0, s1, s2, s3, s4, s5, s6, s7, s8, s9, s10, s11, s12, s13;
        double last = v / 2.0;
        double past = last / 2.0;
        return last / past;
    }

    static void stack(double v) {
        double a;
        double b;
        a = b = v / 3.0;
        System.out.println(compare(a, b));
        // The result is not used.
        divide(v, a);
        System.out.println(compare(a, v));
    }

    static void pair(double a, double b) {
        System.out.println(Ops.rawDcmpl(a, b));
        System.out.println(Ops.rawDcmpg(a, b));
        System.out.println(compare(a, b));
        System.out.println(compare(b, a));
    }

    static void quotient(double a, double b, double expected) {
        double q = divide(a, b);
        System.out.println(kind(q));
        System.out.println(compare(q, expected));
    }

    public static void main(String[] args) {
        pair(1.0, 2.0);
        pair(2.0, 2.0);
        pair(2.0, 1.0);
        pair(-0.0, 0.0);
        pair(Double.NaN, 1.0);
        pair(Double.NaN, Double.NaN);
        pair(Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
        pair(Double.MIN_VALUE, 0.0);
        // Equal after rounding to float, and equal after truncation.
        pair(16777216.0, 16777217.0);
        pair(0.25, 0.75);

        quotient(1.0, 3.0, 0.3333333333333333);
        quotient(1.0, 3.0, 0.33333333333333337);
        quotient(-7.0, 2.0, -3.5);
        quotient(1.0, 0.0, Double.POSITIVE_INFINITY);
        quotient(1.0, -0.0, Double.NEGATIVE_INFINITY);
        quotient(0.0, 0.0, 0.0);
        quotient(0.0, -5.0, 0.0);
        quotient(-0.0, -5.0, 0.0);
        quotient(-5.0, Double.POSITIVE_INFINITY, 0.0);
        quotient(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 0.0);
        quotient(Double.NaN, 1.0, Double.NaN);
        quotient(Double.MAX_VALUE, 0.5, Double.POSITIVE_INFINITY);
        quotient(Double.MIN_NORMAL, 2.0, 1.1125369292536007E-308);
        // Halfway between the smallest subnormal and zero: ties go to even.
        quotient(Double.MIN_VALUE, 2.0, 0.0);
        quotient(-Double.MIN_VALUE, 2.0, 0.0);

        System.out.println(halvings(1.0));
        System.out.println(halvings(Double.MAX_VALUE));
        System.out.println(halvings(Double.NaN));
        System.out.println(halvings(-1.0));

        System.out.println(kind(select(1, -0.0, 0L, 1.0)));
        System.out.println(kind(select(0, 1.0, 0L, -0.0)));
        System.out.println(compare(slots(0, 64.0), 64.0));
        System.out.println(compare(slots(6, 64.0), 0.5));
        System.out.println(compare(even(6.0, 4.0), 0.5625));
        System.out.println(compare(odd(1, 6.0, 4.0), 1.5));
        System.out.println(compare(odd(0, 6.0, 4.0), 2.6666666666666665));
        System.out.println(compare(wide(5.0), 2.0));
        stack(10.0);
    }
}
