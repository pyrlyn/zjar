package com.example;

/**
 * The methods of StrictMath whose results are those of fdlibm. Math has the
 * same results, except that a JVM may give another last digit.
 */
public class Main {
    static final double[] VALUES = {
        0.0, -0.0, 1.0, -1.0, 0.5, -0.5, 2.0, -2.0, 3.0, 10.0, 1000.0, 1e22, 1e23, 0.1, -0.1, 0.7, -0.7, 1.5, -1.5, 5.0, -5.0, 22.5, 40.0, -40.0,
        Math.PI, Math.PI / 2, -Math.PI / 2, Math.PI / 4, 3 * Math.PI / 4, Math.E, 1e5, 823549.6, 823550.0, 1e15, 1e300, -1e300,
        1e-5, 1e-9, -1e-9, 1e-17, 1e-19, -1e-19, 1e-300, 1e-310, -1e-310, Double.MIN_VALUE, -Double.MIN_VALUE, Double.MIN_NORMAL,
        0.9999999999, 1.0000000001, 0.98, -0.98, 0.4142, -0.2929, 0.34657359, 1.0397, -0.3, 0.6744, 0.78, 0.79,
        709.78, 709.7827128933841, 709.8, -745.1332191019411, -745.2, -708.5, 710.4, 710.4758600739439, 710.48, -56.1, 56.0,
        4503599627370497.0, 9007199254740991.0, 9007199254740992.0, 1.8446744073709552E19, Double.MAX_VALUE, -Double.MAX_VALUE,
        Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN,
    };
    static final String[] NAMES = {
        "sin", "cos", "tan", "asin", "acos", "atan", "exp", "expm1", "sinh", "cosh", "tanh", "log", "log10", "log1p", "cbrt",
        "atan2", "hypot", "pow",
    };

    static double strict(int function, double x, double y) {
        switch (function) {
            case 0: return StrictMath.sin(x);
            case 1: return StrictMath.cos(x);
            case 2: return StrictMath.tan(x);
            case 3: return StrictMath.asin(x);
            case 4: return StrictMath.acos(x);
            case 5: return StrictMath.atan(x);
            case 6: return StrictMath.exp(x);
            case 7: return StrictMath.expm1(x);
            case 8: return StrictMath.sinh(x);
            case 9: return StrictMath.cosh(x);
            case 10: return StrictMath.tanh(x);
            case 11: return StrictMath.log(x);
            case 12: return StrictMath.log10(x);
            case 13: return StrictMath.log1p(x);
            case 14: return StrictMath.cbrt(x);
            case 15: return StrictMath.atan2(x, y);
            case 16: return StrictMath.hypot(x, y);
            default: return StrictMath.pow(x, y);
        }
    }

    static double math(int function, double x, double y) {
        switch (function) {
            case 0: return Math.sin(x);
            case 1: return Math.cos(x);
            case 2: return Math.tan(x);
            case 3: return Math.asin(x);
            case 4: return Math.acos(x);
            case 5: return Math.atan(x);
            case 6: return Math.exp(x);
            case 7: return Math.expm1(x);
            case 8: return Math.sinh(x);
            case 9: return Math.cosh(x);
            case 10: return Math.tanh(x);
            case 11: return Math.log(x);
            case 12: return Math.log10(x);
            case 13: return Math.log1p(x);
            case 14: return Math.cbrt(x);
            case 15: return Math.atan2(x, y);
            case 16: return Math.hypot(x, y);
            default: return Math.pow(x, y);
        }
    }

    /** Math may be two units away, in the last place, from StrictMath. */
    static boolean near(double a, double b) {
        return Double.compare(a, b) == 0 || Math.abs(a - b) <= 2 * Math.ulp(b);
    }

    static long state = 0x5eed17;

    static long next() {
        state ^= state << 13;
        state ^= state >>> 7;
        state ^= state << 17;
        return state;
    }

    /** Numbers of all sizes, and more of those where a function changes its way. */
    static double number() {
        long v = next();
        double unit = (v >>> 11) * 0x1p-53;
        switch ((int) (next() & 15)) {
            case 0: return (v >> 40) / 2.0;
            case 1: return v >> (int) (next() & 63);
            case 2: return Double.longBitsToDouble(v & 0x801fffffffffffffL);
            case 3:
            case 4: return Double.longBitsToDouble((v & 0x800fffffffffffffL) | ((1023L + (next() & 127) - 64) << 52));
            case 5: return (v >> 40) * 0.1;
            case 6: return (v >> 60) * 0.5;
            case 7:
            case 8: return (unit - 0.5) * 4;
            case 9: return 1 + (v >> 40) * 0x1p-40;
            case 10: return (unit - 0.5) * 1500;
            case 11: return Math.PI / 2 * (v >> (int) (40 + (next() & 15)));
            case 12: return (unit - 0.5) * 60;
            case 13: return Double.longBitsToDouble(Double.doubleToRawLongBits(((v & 15) - 8) * 0.25) + (next() >> 61));
            case 14: return 1 + (v >> 20) * 0x1p-55;
            default: return Double.longBitsToDouble(v);
        }
    }

    public static void main(String[] args) {
        for (int function = 0; function < 15; function++) {
            for (double x : VALUES) {
                double result = strict(function, x, 0);
                System.out.println(NAMES[function] + "(" + x + ") = " + result + " " + near(math(function, x, 0), result));
            }
        }
        double[] some = {0.0, -0.0, 1.0, -1.0, 2.0, -2.0, 0.5, -0.5, 3.0, -3.0, 1e-300, -1e300, 1e10, 9007199254740993.0, 1.0000000001,
            0.99999999999, 1e-310, 4e9, -4e9, 2e19, 1023.5, -1074.0, Double.MAX_VALUE, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN};
        for (int function = 15; function < 18; function++) {
            for (double x : some) {
                System.out.print(NAMES[function] + "(" + x + ", y) =");
                for (double y : some) {
                    double result = strict(function, x, y);
                    System.out.print(" " + result + (near(math(function, x, y), result) ? "" : "!"));
                }
                System.out.println();
            }
        }
        for (int function = 0; function < 18; function++) {
            long sum = 0;
            int far = 0;
            for (int i = 0; i < 60000; i++) {
                double x = number();
                double y = number();
                double result = strict(function, x, y);
                sum = sum * 31 + Double.doubleToLongBits(result);
                if (!near(math(function, x, y), result)) far++;
            }
            System.out.println(NAMES[function] + " " + sum + " " + far);
        }
    }
}
