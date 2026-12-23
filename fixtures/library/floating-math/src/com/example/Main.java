package com.example;

/** The methods of Math and StrictMath for float and double whose results Java defines to the last bit. */
public class Main {
    static final double[] DOUBLES = {
        0.0, -0.0, 0.5, -0.5, 0.49999999999999994,
        -0.49999999999999994, 1.0, -1.0, 1.5, -1.5,
        2.5, -2.5, 0.1, -3.7, 4.0,
        2.0, 1e-310, -1e-310, Double.MIN_VALUE, -Double.MIN_VALUE,
        Double.MIN_NORMAL, Math.nextDown(Double.MIN_NORMAL), 4503599627370495.5, -4503599627370495.5, 4503599627370497.0,
        9007199254740993.0, 1e18, -1e18, 9.223372036854775E18, 9.223372036854775807E18,
        -9.223372036854775807E18, 2147483647.5, -2147483648.5, 1e300, Double.MAX_VALUE,
        -Double.MAX_VALUE, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN, Double.longBitsToDouble(-1L),
    };
    static final float[] FLOATS = {
        0.0f, -0.0f, 0.5f, -0.5f, 0.49999997f,
        -0.49999997f, 1.0f, -1.0f, 1.5f, -1.5f,
        2.5f, -2.5f, 0.1f, -3.7f, 4.0f,
        1e-40f, -1e-40f, Float.MIN_VALUE, -Float.MIN_VALUE, Float.MIN_NORMAL,
        8388607.5f, -8388607.5f, 8388609.0f, 16777217.0f, 2147483520f,
        2147483648f, -2147483648f, 1e30f, Float.MAX_VALUE, -Float.MAX_VALUE,
        Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NaN, Float.intBitsToFloat(-1),
    };
    static final int[] SCALES = {0, 1, -1, 23, 52, -52, 127, -149, 1000, -1022, -1074, -1100, 2046, 2100, -2100, Integer.MAX_VALUE, Integer.MIN_VALUE};

    static void mathDoubleOne(double a) {
        System.out.print(Math.ceil(a));
        System.out.print(' ');
        System.out.print(Math.floor(a));
        System.out.print(' ');
        System.out.print(Math.rint(a));
        System.out.print(' ');
        System.out.print(Math.sqrt(a));
        System.out.print(' ');
        System.out.print(Math.toRadians(a));
        System.out.print(' ');
        System.out.print(Math.toDegrees(a));
        System.out.print(' ');
        System.out.print(Math.round(a));
        System.out.print(' ');
        System.out.print(Math.abs(a));
        System.out.print(' ');
        System.out.print(Math.ulp(a));
        System.out.print(' ');
        System.out.print(Math.signum(a));
        System.out.print(' ');
        System.out.print(Math.getExponent(a));
        System.out.print(' ');
        System.out.print(Math.nextUp(a));
        System.out.print(' ');
        System.out.print(Math.nextDown(a));
        System.out.print(' ');
        System.out.println();
    }

    static void mathDoubleTwo(double a, double b) {
        System.out.print(Math.IEEEremainder(a, b));
        System.out.print(' ');
        System.out.print(Math.max(a, b));
        System.out.print(' ');
        System.out.print(Math.min(a, b));
        System.out.print(' ');
        System.out.print(Math.copySign(a, b));
        System.out.print(' ');
        System.out.print(Math.nextAfter(a, b));
        System.out.print(' ');
        System.out.print(Math.fma(a, b, -a));
        System.out.print(' ');
        System.out.print(Math.fma(a, a, b));
        System.out.println();
    }

    static void mathFloatOne(float a) {
        System.out.print(Math.round(a));
        System.out.print(' ');
        System.out.print(Math.abs(a));
        System.out.print(' ');
        System.out.print(Math.ulp(a));
        System.out.print(' ');
        System.out.print(Math.signum(a));
        System.out.print(' ');
        System.out.print(Math.getExponent(a));
        System.out.print(' ');
        System.out.print(Math.nextUp(a));
        System.out.print(' ');
        System.out.print(Math.nextDown(a));
        System.out.print(' ');
        System.out.println();
    }

    static void mathFloatTwo(float a, float b) {
        System.out.print(Math.max(a, b));
        System.out.print(' ');
        System.out.print(Math.min(a, b));
        System.out.print(' ');
        System.out.print(Math.copySign(a, b));
        System.out.print(' ');
        System.out.print(Math.nextAfter(a, b));
        System.out.print(' ');
        System.out.print(Math.fma(a, b, -a));
        System.out.print(' ');
        System.out.print(Math.fma(a, a, b));
        System.out.println();
    }

    static void strictmathDoubleOne(double a) {
        System.out.print(StrictMath.ceil(a));
        System.out.print(' ');
        System.out.print(StrictMath.floor(a));
        System.out.print(' ');
        System.out.print(StrictMath.rint(a));
        System.out.print(' ');
        System.out.print(StrictMath.sqrt(a));
        System.out.print(' ');
        System.out.print(StrictMath.toRadians(a));
        System.out.print(' ');
        System.out.print(StrictMath.toDegrees(a));
        System.out.print(' ');
        System.out.print(StrictMath.round(a));
        System.out.print(' ');
        System.out.print(StrictMath.abs(a));
        System.out.print(' ');
        System.out.print(StrictMath.ulp(a));
        System.out.print(' ');
        System.out.print(StrictMath.signum(a));
        System.out.print(' ');
        System.out.print(StrictMath.getExponent(a));
        System.out.print(' ');
        System.out.print(StrictMath.nextUp(a));
        System.out.print(' ');
        System.out.print(StrictMath.nextDown(a));
        System.out.print(' ');
        System.out.println();
    }

    static void strictmathDoubleTwo(double a, double b) {
        System.out.print(StrictMath.IEEEremainder(a, b));
        System.out.print(' ');
        System.out.print(StrictMath.max(a, b));
        System.out.print(' ');
        System.out.print(StrictMath.min(a, b));
        System.out.print(' ');
        System.out.print(StrictMath.copySign(a, b));
        System.out.print(' ');
        System.out.print(StrictMath.nextAfter(a, b));
        System.out.print(' ');
        System.out.print(StrictMath.fma(a, b, -a));
        System.out.print(' ');
        System.out.print(StrictMath.fma(a, a, b));
        System.out.println();
    }

    static void strictmathFloatOne(float a) {
        System.out.print(StrictMath.round(a));
        System.out.print(' ');
        System.out.print(StrictMath.abs(a));
        System.out.print(' ');
        System.out.print(StrictMath.ulp(a));
        System.out.print(' ');
        System.out.print(StrictMath.signum(a));
        System.out.print(' ');
        System.out.print(StrictMath.getExponent(a));
        System.out.print(' ');
        System.out.print(StrictMath.nextUp(a));
        System.out.print(' ');
        System.out.print(StrictMath.nextDown(a));
        System.out.print(' ');
        System.out.println();
    }

    static void strictmathFloatTwo(float a, float b) {
        System.out.print(StrictMath.max(a, b));
        System.out.print(' ');
        System.out.print(StrictMath.min(a, b));
        System.out.print(' ');
        System.out.print(StrictMath.copySign(a, b));
        System.out.print(' ');
        System.out.print(StrictMath.nextAfter(a, b));
        System.out.print(' ');
        System.out.print(StrictMath.fma(a, b, -a));
        System.out.print(' ');
        System.out.print(StrictMath.fma(a, a, b));
        System.out.println();
    }

    public static void main(String[] args) {
        for (double a : DOUBLES) {
            mathDoubleOne(a);
            for (double b : DOUBLES) mathDoubleTwo(a, b);
            for (int by : SCALES) {
                System.out.print(Math.scalb(a, by));
                System.out.print(' ');
            }
            System.out.println();
        }
        for (float a : FLOATS) {
            mathFloatOne(a);
            for (float b : FLOATS) mathFloatTwo(a, b);
            for (int by : SCALES) {
                System.out.print(Math.scalb(a, by));
                System.out.print(' ');
            }
            System.out.println();
        }
        boolean inside = true;
        double sum = 0;
        for (int i = 0; i < 10000; i++) {
            double value = Math.random();
            inside &= value >= 0 && value < 1;
            sum += value;
        }
        System.out.println(inside && sum > 4000 && sum < 6000);
        for (double a : DOUBLES) {
            strictmathDoubleOne(a);
            for (double b : DOUBLES) strictmathDoubleTwo(a, b);
            for (int by : SCALES) {
                System.out.print(StrictMath.scalb(a, by));
                System.out.print(' ');
            }
            System.out.println();
        }
        for (float a : FLOATS) {
            strictmathFloatOne(a);
            for (float b : FLOATS) strictmathFloatTwo(a, b);
            for (int by : SCALES) {
                System.out.print(StrictMath.scalb(a, by));
                System.out.print(' ');
            }
            System.out.println();
        }
        inside = true;
        sum = 0;
        for (int i = 0; i < 10000; i++) {
            double value = StrictMath.random();
            inside &= value >= 0 && value < 1;
            sum += value;
        }
        System.out.println(inside && sum > 4000 && sum < 6000);
        // The sign of a double only.
        System.out.println(Math.nextAfter(0.0f, -1e-300) + " " + Math.nextAfter(1.0f, 1.0 + 1e-12) + " " + Math.nextAfter(-0.0f, 0.0));
        System.out.println(Math.PI + Math.E + StrictMath.PI);
    }
}
