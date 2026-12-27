package com.example;

import java.util.Formatter;
import java.util.IllegalFormatException;
import java.util.Locale;

/** Random formats for random values: right ones with one value, and ones that are often wrong. */
public final class Main {
    private static final String[] TEXT = {"", "a", "text", "Stra\u00dfe", "\ud83d\ude00x", "null", "I\u0130i\u0131"};
    private static final double[] REAL = {
        0.0, -0.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.MIN_VALUE, Double.MAX_VALUE, Double.MIN_NORMAL, 1, -1, 10, 0.5, 9.5, 99.5, 0.95, 9.9999995, 999999.5, 0.00009999995,
    };
    private static long state = 0x9E3779B97F4A7C15L;

    private Main() {
    }

    private static long next() {
        state ^= state << 13;
        state ^= state >>> 7;
        state ^= state << 17;
        return state * 0x2545F4914F6CDD1DL;
    }

    private static int below(int limit) {
        return (int) ((next() >>> 33) % limit);
    }

    private static double real() {
        switch (below(8)) {
            case 0:
                return Double.longBitsToDouble(next());
            case 1:
                return (next() >> 40) / 1000.0;
            case 2:
                return below(2000) / 8.0 - 100;
            case 3:
                return Float.intBitsToFloat((int) next());
            case 4: {
                double value = below(100000);
                for (int i = below(12); i > 0; i--) {
                    value /= 10;
                }
                return value;
            }
            case 5: {
                double value = below(1000);
                for (int i = below(25); i > 0; i--) {
                    value *= 10;
                }
                return value;
            }
            case 6:
                return Double.longBitsToDouble(next() >>> 12 >>> below(52));
            default:
                return REAL[below(REAL.length)];
        }
    }

    private static Object value(int kind) {
        long whole = next() >> below(64);
        switch (kind) {
            case 0:
                return real();
            case 1:
                return (float) real();
            case 2:
                return whole;
            case 3:
                return (int) whole;
            case 4:
                return (short) whole;
            case 5:
                return (byte) whole;
            case 6:
                return (char) (below(3) == 0 ? below(65536) : 32 + below(95));
            case 7:
                return below(2) == 0;
            case 8:
                return null;
            default:
                return TEXT[below(TEXT.length)];
        }
    }

    private static char one(String of) {
        return of.charAt(below(of.length()));
    }

    private static void flags(StringBuilder format, String of, int most) {
        int start = format.length();
        for (int i = below(most + 1); i > 0; i--) {
            char flag = one(of);
            if (format.indexOf(String.valueOf(flag), start) < 0 || below(30) == 0) {
                format.append(flag);
            }
        }
    }

    /** One that mostly fits the value. */
    private static String fitting(Object value) {
        String conversions = value instanceof Double || value instanceof Float ? "eEfgGaAsbh"
            : value instanceof Number ? "dxXodSbH"
            : value instanceof Character ? "cCsSbh"
            : value == null ? "dxXoeEfgGaAcCsSbBhH" : "sSbBhH";
        char conversion = one(conversions);
        boolean isReal = "eEfgGaA".indexOf(conversion) >= 0;
        boolean isWhole = "dxXo".indexOf(conversion) >= 0;
        String flags = switch (conversion) {
            case 'd' -> "+ ,(";
            case 'x', 'X', 'o' -> "#";
            case 'f' -> "#+ ,(";
            case 'g', 'G' -> "+ ,(";
            case 'e', 'E' -> "#+ (";
            case 'a', 'A' -> "#+ ";
            default -> "";
        };
        StringBuilder format = new StringBuilder("%");
        boolean width = below(2) == 0;
        if (width) {
            flags += (isReal || isWhole) && below(2) == 0 ? "00" : "-";
        }
        if (!flags.isEmpty()) {
            flags(format, flags, 3);
        }
        if (width) {
            format.append(1 + below(below(10) == 0 ? 60 : 25));
        }
        if (!isWhole && conversion != 'c' && conversion != 'C' && below(2) == 0) {
            format.append('.').append(below(below(8) == 0 ? 40 : 14));
        }
        return format.append(conversion).toString();
    }

    private static String any() {
        StringBuilder format = new StringBuilder();
        for (int i = below(3); i >= 0; i--) {
            if (below(3) == 0) {
                format.append(TEXT[below(TEXT.length)]);
            }
            format.append('%');
            if (below(5) == 0) {
                format.append(below(5)).append('$');
            }
            if (below(3) == 0) {
                flags(format, "-#+ 0,(<", 2);
            }
            if (below(3) == 0) {
                format.append(below(20));
            }
            if (below(4) == 0) {
                format.append('.');
                if (below(8) != 0) {
                    format.append(below(9));
                }
            }
            format.append(below(20) == 0 ? (char) (33 + below(94)) : one("dxXosSbBhHcCeEfgGaA%nTtqZD"));
        }
        return format.toString();
    }

    public static void main(String[] args) {
        for (int block = 0; block < 60; block++) {
            int hash = 0;
            for (int i = 0; i < 500; i++) {
                Object[] values;
                String format;
                if (below(4) != 0) {
                    Object value = value(below(3) == 0 ? below(10) : below(2));
                    values = new Object[] {value};
                    format = fitting(value);
                } else {
                    // No `Long`, which %t would take.
                    values = new Object[] {value(3 + below(7)), value(below(2))};
                    format = any();
                }
                String text;
                try {
                    text = i % 2 == 0 ? String.format(Locale.ROOT, format, values) : new Formatter(Locale.US).format(format, values).toString();
                } catch (IllegalFormatException e) {
                    text = e.toString();
                }
                hash = 31 * hash + text.hashCode();
                if (i % 100 == 0) {
                    System.out.println(format + " " + text);
                }
            }
            System.out.println(hash);
        }
    }
}
