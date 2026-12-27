package com.example;

public final class Main {
    static final int[] INTS = {0, 1, -1, 2, 7, 10, -10, 255, 0x12345678, 0x80, 1 << 30, Integer.MAX_VALUE, Integer.MIN_VALUE, 0xF0F0F0F0};
    static final long[] LONGS = {0, 1, -1, 36, -36, 1L << 32, 0x123456789ABCDEFL, Long.MAX_VALUE, Long.MIN_VALUE, 0xFFFFFFFFL, -1L << 33};
    static final double[] DOUBLES = {0.0, -0.0, 1.5, -2.25, Double.MIN_VALUE, Double.MAX_VALUE, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};

    static void ints(int v) {
        System.out.println(v + " " + Integer.toBinaryString(v) + " " + Integer.toOctalString(v) + " " + Integer.toHexString(v) + " " + Integer.toUnsignedString(v) + " " + Integer.toUnsignedLong(v));
        System.out.println(Integer.bitCount(v) + " " + Integer.numberOfLeadingZeros(v) + " " + Integer.numberOfTrailingZeros(v) + " " + Integer.highestOneBit(v) + " " + Integer.lowestOneBit(v)
            + " " + Integer.reverse(v) + " " + Integer.reverseBytes(v) + " " + Integer.signum(v));
        for (int by = -33; by <= 33; by += 11) System.out.print(Integer.rotateLeft(v, by) + " " + Integer.rotateRight(v, by) + " ");
        System.out.println(Integer.toString(v, 2) + " " + Integer.toString(v, 36) + " " + Integer.toString(v, 1) + " " + Integer.toString(v, 37) + " " + Integer.toUnsignedString(v, 7));
        for (int w : INTS) {
            System.out.print(Integer.max(v, w) + " " + Integer.min(v, w) + " " + Integer.sum(v, w) + " " + Integer.compare(v, w) + " " + Integer.compareUnsigned(v, w) + " ");
            if (w != 0) System.out.print(Integer.divideUnsigned(v, w) + " " + Integer.remainderUnsigned(v, w) + ", ");
        }
        System.out.println();
    }

    static void longs(long v) {
        System.out.println(v + " " + Long.toBinaryString(v) + " " + Long.toOctalString(v) + " " + Long.toHexString(v) + " " + Long.toUnsignedString(v));
        System.out.println(Long.bitCount(v) + " " + Long.numberOfLeadingZeros(v) + " " + Long.numberOfTrailingZeros(v) + " " + Long.highestOneBit(v) + " " + Long.lowestOneBit(v)
            + " " + Long.reverse(v) + " " + Long.reverseBytes(v) + " " + Long.signum(v));
        for (int by = -65; by <= 65; by += 13) System.out.print(Long.rotateLeft(v, by) + " " + Long.rotateRight(v, by) + " ");
        System.out.println(Long.toString(v, 2) + " " + Long.toString(v, 36) + " " + Long.toString(v, 0) + " " + Long.toUnsignedString(v, 35));
        for (long w : LONGS) {
            System.out.print(Long.max(v, w) + " " + Long.min(v, w) + " " + Long.sum(v, w) + " " + Long.compare(v, w) + " " + Long.compareUnsigned(v, w) + " ");
            if (w != 0) System.out.print(Long.divideUnsigned(v, w) + " " + Long.remainderUnsigned(v, w) + ", ");
        }
        System.out.println();
    }

    static void doubles(double v) {
        float f = (float) v;
        System.out.println(v + " " + Double.doubleToLongBits(v) + " " + Double.doubleToRawLongBits(v) + " " + Double.longBitsToDouble(Double.doubleToLongBits(v)) + " " + Double.isNaN(v) + Double.isInfinite(v) + Double.isFinite(v)
            + Double.valueOf(v).isNaN() + Double.valueOf(v).isInfinite());
        System.out.println(f + " " + Float.floatToIntBits(f) + " " + Float.floatToRawIntBits(f) + " " + Float.intBitsToFloat(Float.floatToIntBits(f)) + " " + Float.isNaN(f) + Float.isInfinite(f) + Float.isFinite(f)
            + Float.valueOf(f).isNaN() + Float.valueOf(f).isInfinite());
        for (double w : DOUBLES) {
            float g = (float) w;
            System.out.print(Double.max(v, w) + " " + Double.min(v, w) + " " + Double.sum(v, w) + " " + Double.compare(v, w) + " " + Float.max(f, g) + " " + Float.min(f, g) + " " + Float.sum(f, g) + " " + Float.compare(f, g) + ", ");
        }
        System.out.println();
    }

    /** Of all characters of Unicode. */
    static void digits() {
        int sum = 0;
        for (int c = -1; c <= 0x110000; c++) {
            sum = 31 * sum + Character.digit(c, 36) + 3 * Character.digit(c, 10) + 5 * Character.digit(c, 16);
            if (Character.isDigit(c)) sum += 7;
            if (Character.isWhitespace(c)) sum += 11;
        }
        for (int c = 0; c <= 0xFFFF; c++) {
            sum = 31 * sum + Character.digit((char) c, 11);
            if (Character.isDigit((char) c)) sum += 7;
            if (Character.isWhitespace((char) c)) sum += 11;
        }
        System.out.println(sum + " " + Character.digit('a', 37) + Character.digit('1', 1) + Character.digit('1', 2));
        for (int digit = -1; digit < 38; digit++) System.out.print((int) Character.forDigit(digit, 36) + "," + (int) Character.forDigit(digit, 12) + "," + (int) Character.forDigit(digit, 37) + " ");
        System.out.println();
    }

    public static void main(String[] args) {
        for (int v : INTS) ints(v);
        for (long v : LONGS) longs(v);
        for (double v : DOUBLES) doubles(v);
        digits();
        double nan = Double.longBitsToDouble(0xFFF8000000000123L);
        float other = Float.intBitsToFloat(0xFFC00123);
        System.out.println(Double.doubleToLongBits(nan) + " " + Double.doubleToRawLongBits(nan) + " " + Double.compare(nan, Double.NaN) + " " + Double.doubleToRawLongBits(Double.max(nan, Double.NaN)));
        System.out.println(Float.floatToIntBits(other) + " " + Float.floatToRawIntBits(other) + " " + Float.compare(other, Float.NaN) + " " + Float.floatToRawIntBits(Float.max(1, other)));
        System.out.println(Integer.rotateLeft(5, Integer.MIN_VALUE) + " " + Integer.rotateRight(5, Integer.MIN_VALUE + 1) + " " + Long.rotateLeft(5, Integer.MIN_VALUE + 1) + " " + Long.rotateRight(5, Integer.MIN_VALUE));
        System.out.println(Byte.toUnsignedInt((byte) -1) + " " + Byte.toUnsignedLong((byte) -128) + " " + Short.toUnsignedInt((short) -1) + " " + Short.toUnsignedLong((short) 5));
        System.out.println(Boolean.logicalAnd(true, false) + " " + Boolean.logicalOr(true, false) + " " + Boolean.logicalXor(true, true));
        for (int i = 0; i < 4; i++) {
            try {
                System.out.println(i == 0 ? Integer.divideUnsigned(1, 0) : i == 1 ? Integer.remainderUnsigned(1, 0) : i == 2 ? Long.divideUnsigned(1, 0) : Long.remainderUnsigned(1, 0));
            } catch (ArithmeticException e) {
                System.out.println(e.getMessage());
            }
        }
    }
}
