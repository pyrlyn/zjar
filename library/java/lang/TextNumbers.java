package java.lang;

import java.util.Objects;

/** What `Integer` and `Long` read from a part of a text, and numbers without a sign. They call these methods. */
final class TextNumbers {
    private TextNumbers() {
    }

    static int parseInt(CharSequence s, int beginIndex, int endIndex, int radix) {
        return (int) parse(s, beginIndex, endIndex, radix, Integer.MIN_VALUE);
    }

    static long parseLong(CharSequence s, int beginIndex, int endIndex, int radix) {
        return parse(s, beginIndex, endIndex, radix, Long.MIN_VALUE);
    }

    static int parseUnsignedInt(CharSequence s, int beginIndex, int endIndex, int radix) {
        check(s, beginIndex, endIndex);
        if (beginIndex == endIndex) throw new NumberFormatException("");
        return unsignedInt(s, beginIndex, endIndex, radix, null);
    }

    static int parseUnsignedInt(String s, int radix) {
        if (s == null) throw new NumberFormatException("Cannot parse null string");
        if (s.isEmpty()) return Integer.parseInt(s, radix);
        return unsignedInt(s, 0, s.length(), radix, s);
    }

    static long parseUnsignedLong(CharSequence s, int beginIndex, int endIndex, int radix) {
        check(s, beginIndex, endIndex);
        if (beginIndex == endIndex) throw empty(radix);
        return unsignedLong(s, beginIndex, endIndex, radix, null);
    }

    static long parseUnsignedLong(String s, int radix) {
        if (s == null) throw new NumberFormatException("Cannot parse null string");
        if (s.isEmpty()) return Long.parseLong(s, radix);
        return unsignedLong(s, 0, s.length(), radix, s);
    }

    /** The messages about a whole text are other ones, and so are those about a short number. */
    private static int unsignedInt(CharSequence s, int begin, int end, int radix, String whole) {
        checkSign(s.charAt(begin), s);
        int length = end - begin;
        if (length <= 5 || radix == 10 && length <= 9) return whole != null ? Integer.parseInt(whole, radix) : parseInt(s, begin, end, radix);
        long number = whole != null ? Long.parseLong(whole, radix) : parseLong(s, begin, end, radix);
        if (number >>> 32 != 0) throw new NumberFormatException("String value " + s + " exceeds range of unsigned int.");
        return (int) number;
    }

    private static long unsignedLong(CharSequence s, int begin, int end, int radix, String whole) {
        CharSequence part = s.subSequence(begin, end);
        checkSign(part.charAt(0), part);
        int length = end - begin;
        if (length <= 12 || radix == 10 && length <= 18) return whole != null ? Long.parseLong(whole, radix) : parseLong(s, begin, end, radix);
        long first = parseLong(s, begin, end - 1, radix);
        int last = Character.digit(s.charAt(end - 1), radix);
        if (last < 0) throw new NumberFormatException("Bad digit at end of " + part);
        if (Long.compareUnsigned(first, Long.divideUnsigned(-1L - last, radix)) > 0) throw new NumberFormatException("String value " + part + " exceeds range of unsigned long.");
        return first * radix + last;
    }

    private static NumberFormatException empty(int radix) {
        return new NumberFormatException("For input string: \"\"" + (radix == 10 ? "" : " under radix " + radix));
    }

    private static void checkSign(char first, CharSequence s) {
        if (first == '-') throw new NumberFormatException("Illegal leading minus sign on unsigned string " + s + ".");
    }

    private static void check(CharSequence s, int begin, int end) {
        Objects.requireNonNull(s);
        if (begin < 0 || begin > end || end > s.length()) throw new IndexOutOfBoundsException();
    }

    /** Counts down from 0, because there is one negative number more. */
    private static long parse(CharSequence s, int begin, int end, int radix, long least) {
        check(s, begin, end);
        if (radix < Character.MIN_RADIX) throw new NumberFormatException("radix " + radix + " less than Character.MIN_RADIX");
        if (radix > Character.MAX_RADIX) throw new NumberFormatException("radix " + radix + " greater than Character.MAX_RADIX");
        if (begin == end) throw least == Long.MIN_VALUE ? new NumberFormatException("") : empty(radix);
        int i = begin;
        char sign = s.charAt(i);
        if (sign == '-' || sign == '+') {
            if (++i == end) throw bad(s, begin, end, i);
        }
        long limit = sign == '-' ? least : least + 1, number = 0;
        for (; i < end; i++) {
            int digit = Character.digit(s.charAt(i), radix);
            if (digit < 0 || number < limit / radix || number * radix < limit + digit) throw bad(s, begin, end, i);
            number = number * radix - digit;
        }
        return sign == '-' ? number : -number;
    }

    private static NumberFormatException bad(CharSequence s, int begin, int end, int at) {
        return new NumberFormatException("Error at index " + (at - begin) + " in: \"" + s.subSequence(begin, end) + "\"");
    }
}
