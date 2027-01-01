package java.lang;

/** What {@code Double} and {@code Float} write with the base 16. They call these methods. */
final class HexNumbers {
    private HexNumbers() {
    }

    static String toHexString(double d) {
        if (d != d || d - d != 0) return Double.toString(d);
        long bits = Double.doubleToRawLongBits(d);
        int exponent = (int) (bits >>> 52) & 0x7FF;
        return text(bits < 0, exponent != 0, bits & 0xFFFFFFFFFFFFFL, 13, d == 0 ? 0 : Math.max(exponent, 1) - 1023);
    }

    static String toHexString(float f) {
        if (f != f || f - f != 0) return Float.toString(f);
        int bits = Float.floatToRawIntBits(f);
        int exponent = bits >>> 23 & 0xFF;
        // 23 bits are six digits with an empty bit at the end.
        return text(bits < 0, exponent != 0, (bits & 0x7FFFFFL) << 1, 6, f == 0 ? 0 : Math.max(exponent, 1) - 127);
    }

    private static String text(boolean negative, boolean normal, long digits, int count, int exponent) {
        StringBuilder out = new StringBuilder(24);
        if (negative) out.append('-');
        out.append(normal ? "0x1." : "0x0.");
        while (count > 1 && (digits & 15) == 0) {
            digits >>>= 4;
            count--;
        }
        for (int i = count - 1; i >= 0; i--) out.append(Character.forDigit((int) (digits >>> 4 * i) & 15, 16));
        return out.append('p').append(exponent).toString();
    }
}
