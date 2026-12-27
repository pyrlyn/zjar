package com.example;

import java.util.IllegalFormatException;
import java.util.Locale;

/** What each conversion does with flags, a width, a precision and values of all types. */
public final class Main {
    private static final String[] WHOLE = {"%d", "%5d|", "%-5d|", "%05d", "%+d", "% d", "%(d", "%,d", "%,012d", "%+,010d", "%(,014d", "%-+,14d|", "%x", "%#x", "%X", "%#012X", "%-8x|", "%4x", "%o", "%#o", "%#012o"};
    private static final String[] REAL = {
        "%f", "%.0f", "%#.0f", "%.1f", "%.2f", "%.20f", "%+.1f", "% .1f", "%08.2f", "%(,.3f", "%-12.1f|", "%0(,16.2f", "%12.3f", "%e", "%.0e", "%#.0e", "%.1e", "%.20e", "%E", "%014.3e",
        "%(e", "%#16.0e", "%g", "%.0g", "%.1g", "%.3G", "%.20g", "%,g", "%(,014g", "%a", "%A", "%.0a", "%.1a", "%.2a", "%.12a", "%.13a", "%.15a", "%012a", "%012.1a", "%020.15a", "%-20a|", "%20.3a|", "%+020.3a", "% .3a", "%#a",
    };
    private static final String[] ALL = {"%s", "%S", "%8.2s|", "%-8s|", "%.0s|", "%b", "%5B|", "%.1b", "%-7b|", "%h", "%H", "%10.3h|"};
    private static final String[] OF_CHARACTER = {"%c", "%C", "%4c|", "%-4C|"};

    private Main() {
    }

    private static void show(String format, Object... values) {
        String text;
        try {
            text = "[" + String.format(Locale.ROOT, format, values) + "]";
        } catch (IllegalFormatException e) {
            text = e.toString();
        }
        System.out.println(format + " " + text);
    }

    private static void all(Object[] values, String[]... formats) {
        for (Object value : values) {
            System.out.println("== " + value);
            for (String[] some : formats) {
                for (String format : some) {
                    show(format, value);
                }
            }
        }
    }

    public static void main(String[] args) {
        if (args.length != 0) {
            System.out.printf("%s %tY%n", args[0], 0L);
            return;
        }
        all(new Object[] {0, 7, -1234567, Integer.MIN_VALUE, (byte) -1, (short) -2, -3L, Long.MIN_VALUE, Long.MAX_VALUE, 999, 1000}, WHOLE);
        all(new Object[] {
            0.0, -0.0, 0.1, 0.1f, 1e23, 2e-3, 0.125, 1.005, 2.5, 0.5, 9.995, 99.95, 1e16, 1.2345678901234567e20, 1e300, 5e-324, 4.9e-5, 1e-4, 0.00009999995, 123456.5, 999999.5, -12345.678, 9999995.0, 1e10,
            Double.MIN_NORMAL, 2.2250738585072009E-308, Double.MAX_VALUE, 1.9999999999999998, 1.96875, -3.0, 1.40129846E-45f, Double.NaN, Float.NaN, Double.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY,
        }, REAL);
        all(new Object[] {null, 'c', "text", true, false, 1.5f, 1.5, -1, new int[0].length, "Stra\u00dfe", "\ud83d\ude00", ""}, ALL);
        all(new Object[] {'a', 'B', '\ud83d', 65, 0x1F600, (byte) 66, (short) 0x3b1, 0x10FFFF}, OF_CHARACTER);
        // Of another type, or null.
        all(new Object[] {null, 'c', "text", 1.5, 1.5f, 1, -1L, true, new Object[0].length}, WHOLE, OF_CHARACTER, new String[] {"%.1f", "%08.1f|", "%e", "%G", "%A"});
        all(new Object[] {null, 'c', "text", 1.5, 1.5f, 1, (short) 1, true}, new String[] {"%tY", "%TB|", "%-9tY|", "%9TA|"});
        show("%c", -1);
        show("%c", 0x110000);
        show("%c", (short) -5);
        show("%#x %#o %+x % o %(X", 1, 2, 3, 4, 5);
        show("%+x", (Object) null);
        show("%( o", -1);
        show("%+(x", -1);
        show("100%%%n%5%|%-5%|");
        System.out.println(String.format(Locale.US, "%,d %,.2f", 1234567, 1234567.891));
        System.out.println(String.format((Locale) null, "%,d %,.2f %S", 1234567, 1234567.891, "a\u00dfi"));
        System.out.println("%d-%s".formatted(1, 2));
        System.out.printf("%d and %s%n", 1, "more").printf(Locale.ROOT, "%.1f%n", 2.25);
        System.out.println(String.format("%x %5c %-4s|", 1, (int) 'c', 3));
        System.out.format("%x%n", 255).format(Locale.ENGLISH, "%o%n", 8);
        Errors.main();
    }
}
