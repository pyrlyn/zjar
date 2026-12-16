package com.example;

/**
 * double addition, subtraction, multiplication, negation and the conversions
 * from and to int and long. Operands are arguments, so javac cannot compute the
 * results.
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

    static double add(double a, double b) {
        return a + b;
    }

    static double subtract(double a, double b) {
        return a - b;
    }

    static double multiply(double a, double b) {
        return a * b;
    }

    static double negate(double v) {
        return -v;
    }

    static double ofInt(int v) {
        return v;
    }

    static double ofLong(long v) {
        return v;
    }

    static int toInt(double v) {
        return (int) v;
    }

    static long toLong(double v) {
        return (long) v;
    }

    static void arithmetic(double a, double b) {
        show(add(a, b));
        show(subtract(a, b));
        show(subtract(b, a));
        show(multiply(a, b));
        show(negate(a));
    }

    static void convert(double v) {
        System.out.println(toInt(v));
        System.out.println(toLong(v));
        System.out.println((byte) v);
        System.out.println((int) (char) v);
    }

    /** Java rounds the product before the addition; a fused operation does not. */
    static double multiplyAdd(double a, double b, double c) {
        return a * b + c;
    }

    static double multiplySubtract(double a, double b, double c) {
        return c - a * b;
    }

    /** Enough steps that LLVM cannot compute the sum itself, which would hide a fused operation. */
    static double residue(int n) {
        double sum = 0.0;
        for (int i = 1; i <= n; i++) {
            double x = i * 0x1p-30;
            sum = sum + multiplyAdd(1.0 + x, 1.0 - x, -1.0);
            sum = sum + 2.0 * multiplySubtract(1.0 + x, 1.0 - x, 1.0);
        }
        return sum;
    }

    /** Only equal to a when the additions are not reordered. */
    static double there(double a, double b) {
        return a + b - b;
    }

    static double squareRoot(double v) {
        double x = v;
        for (int i = 0; i < 40; i++) {
            x = 0.5 * (x + v / x);
        }
        return x;
    }

    /** Compound assignment converts to double and back. */
    static int grow(int n) {
        int size = 10;
        for (int i = 0; i < n; i++) {
            size *= 1.5;
        }
        long total = size;
        total += 0.75;
        return (int) total;
    }

    public static void main(String[] args) {
        arithmetic(0.1, 0.2);
        arithmetic(0.0, 0.0);
        arithmetic(-0.0, 0.0);
        arithmetic(-0.0, -0.0);
        arithmetic(1e16, 1.0);
        arithmetic(9007199254740992.0, 1.0);
        arithmetic(-123.456, 789.0123);
        arithmetic(Double.MAX_VALUE, Double.MAX_VALUE);
        arithmetic(Double.MIN_NORMAL, Double.MIN_VALUE);
        arithmetic(Double.MIN_VALUE, -0.5);
        arithmetic(1e-200, 1e-160);
        arithmetic(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
        arithmetic(Double.NEGATIVE_INFINITY, 0.0);
        arithmetic(Double.NaN, 1.0);

        show(multiplyAdd(1.0 + 0x1p-30, 1.0 - 0x1p-30, -1.0));
        show(multiplySubtract(1.0 + 0x1p-30, 1.0 - 0x1p-30, 1.0));
        show(residue(1000));
        show(there(1.0, 1e16));
        show(squareRoot(2.0));
        show(squareRoot(1e300));
        System.out.println(grow(0));
        System.out.println(grow(20));

        show(ofInt(0));
        show(ofInt(-1));
        show(ofInt(Integer.MIN_VALUE));
        show(ofInt(Integer.MAX_VALUE));
        show(ofLong(0L));
        // The first long that a double cannot hold, and both ties around it.
        show(ofLong(9007199254740993L));
        show(ofLong(9007199254740995L));
        show(ofLong(-9007199254740993L));
        show(ofLong(Long.MAX_VALUE));
        show(ofLong(Long.MIN_VALUE));

        convert(0.0);
        convert(-0.0);
        convert(0.9999999999999999);
        convert(-1.5);
        convert(Double.NaN);
        convert(Double.POSITIVE_INFINITY);
        convert(Double.NEGATIVE_INFINITY);
        convert(2147483647.5);
        convert(2147483648.0);
        convert(-2147483648.5);
        convert(-2147483649.0);
        convert(9223372036854774784.0);
        convert(9223372036854775808.0);
        convert(-9223372036854775808.0);
        convert(-9223372036854777856.0);
        convert(4294967301.25);
        convert(Double.MIN_VALUE);
        convert(Double.MAX_VALUE);
    }
}
