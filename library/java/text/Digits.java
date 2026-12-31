package java.text;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** The digits of a number that is written: 0.d1d2d3... times ten to the power of `point`. */
final class Digits {
    final boolean negative;
    /** Neither the first nor the last is a zero. */
    private String digits;
    int point;
    /** The number if it is a `double`, whose digits are only the shortest that tell it from others, or else 0. */
    private final double exact;
    /** Whether zeros were cut from the end. */
    private final boolean zeros;

    Digits(boolean negative, String digits, int point, double exact) {
        this.negative = negative;
        this.exact = exact;
        int from = 0;
        int to = digits.length();
        while (from < to && digits.charAt(from) == '0') from++;
        while (from < to && digits.charAt(to - 1) == '0') to--;
        zeros = to < digits.length();
        this.digits = digits.substring(from, to);
        this.point = from == to ? 0 : point - from;
    }

    Digits(boolean negative, double number) {
        this(negative, text(number), point(number), number);
    }

    /** What `Double.toString` writes, without the point and the exponent. */
    private static String text(double number) {
        String text = Double.toString(number);
        int end = text.indexOf('E');
        int point = text.indexOf('.');
        return text.substring(0, point) + text.substring(point + 1, end < 0 ? text.length() : end);
    }

    private static int point(double number) {
        String text = Double.toString(number);
        int end = text.indexOf('E');
        return text.indexOf('.') + (end < 0 ? 0 : Integer.parseInt(text.substring(end + 1)));
    }

    double value() {
        double size = digits.isEmpty() ? 0 : Double.parseDouble("0." + digits + "E" + point);
        return negative ? -size : size;
    }

    int count() {
        return digits.length();
    }

    /** From 0. There are zeros before and after the digits. */
    int at(int index) {
        return index >= 0 && index < digits.length() ? digits.charAt(index) - '0' : 0;
    }

    void roundFraction(int maximum, RoundingMode mode) {
        long keep = (long) maximum + point;
        if (keep < 0) {
            digits = "";
            point = 0;
        } else if (keep < digits.length()) {
            cut((int) keep, mode);
        }
    }

    void round(int maximum, RoundingMode mode) {
        if (maximum < digits.length()) cut(maximum, mode);
    }

    private void cut(int keep, RoundingMode mode) {
        boolean up = up(keep, mode);
        int end = keep;
        if (up) {
            while (end > 0 && digits.charAt(end - 1) == '9') end--;
            if (end == 0) {
                digits = "1";
                point++;
                return;
            }
            digits = digits.substring(0, end - 1) + (char) (digits.charAt(end - 1) + 1);
            return;
        }
        while (end > 0 && digits.charAt(end - 1) == '0') end--;
        digits = digits.substring(0, end);
        if (end == 0) point = 0;
    }

    /** Whether the number without the digits from here on is too small. There is at least one, and the last is not 0. */
    private boolean up(int from, RoundingMode mode) {
        switch (mode) {
            case UP: return true;
            case DOWN: return false;
            case CEILING: return !negative;
            case FLOOR: return negative;
            case UNNECESSARY: throw new ArithmeticException("Rounding needed with the rounding mode being set to RoundingMode.UNNECESSARY");
            default:
        }
        int next = digits.charAt(from) - '0';
        if (next != 5 || from + 1 < digits.length()) return next >= 5;
        int side = exact == 0 ? 0 : new BigDecimal(exact).compareTo(new BigDecimal(Double.toString(exact)));
        if (side != 0) return side > 0;
        // Java does not see the half in a double without a fraction, nor, if it rounds down, in 0.50.
        if (exact != 0 && exact < 0x1p63 && exact == Math.rint(exact) || mode == RoundingMode.HALF_DOWN && from == 0 && zeros) return true;
        return mode == RoundingMode.HALF_UP || mode == RoundingMode.HALF_EVEN && at(from - 1) % 2 != 0;
    }
}
