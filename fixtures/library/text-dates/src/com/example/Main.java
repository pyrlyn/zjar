package com.example;

import java.text.AttributedCharacterIterator;
import java.text.FieldPosition;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Random;
import java.util.TimeZone;

/** Random patterns and texts for SimpleDateFormat, there and back. */
public class Main {
    static Locale[] L = {Locale.ROOT, Locale.ENGLISH, Locale.US, Locale.UK};
    static String[] Z = {"UTC", "GMT", "America/New_York", "Europe/Kiev", "Asia/Kolkata", "Europe/London", "GMT+05:30", "GMT-08:00", "America/Los_Angeles",
            "Australia/Lord_Howe", "PST", "Pacific/Apia", "Asia/Tokyo", "CST", "Africa/Casablanca", "America/St_Johns"};
    static String C = "GyMdkHmsSEDFwWahKzZYuXL";
    static Object t(java.util.function.Supplier<Object> s) {
        try {
            return s.get();
        } catch (Exception e) {
            return e.toString();
        }
    }

    static String pat(Random r) {
        StringBuilder b = new StringBuilder();
        int n = 1 + r.nextInt(6);
        for (int i = 0; i < n; i++) {
            char c = C.charAt(r.nextInt(C.length()));
            int k = 1 + r.nextInt(5);
            if (c == 'X') k = 1 + r.nextInt(3);
            for (int j = 0; j < k; j++) b.append(c);
            switch (r.nextInt(9)) {
                case 0:
                case 1:
                    b.append(' ');
                    break;
                case 2:
                    b.append('-');
                    break;
                case 3:
                    b.append(':');
                    break;
                case 4:
                    b.append("'T'");
                    break;
                case 5:
                    b.append("''");
                    break;
                case 6:
                    b.append(", ");
                    break;
                default:
            }
        }
        if (r.nextInt(60) == 0) b.append('j');
        if (r.nextInt(60) == 0) b.append('\'');
        return b.toString();
    }

    static long when(Random r) {
        switch (r.nextInt(6)) {
            case 0:
                return r.nextInt() * 1000L;
            case 1:
                return (long)(r.nextGaussian() * 4e13);
            case 2:
                return 1700000000000L + r.nextInt();
            case 3:
                return r.nextInt(100000);
            case 4:
                return-62135769600000L + r.nextInt();
            default:
                return (long)(r.nextDouble() * 4.1e12);
        }
    }

    static String mess(Random r, String s) {
        StringBuilder b = new StringBuilder(s);
        int n = r.nextInt(3);
        for (int i = 0; i < n; i++) {
            int p = r.nextInt(b.length() + 1);
            switch (r.nextInt(5)) {
                case 0:
                    b.insert(p, "0123456789-+: ,.Zz".charAt(r.nextInt(18)));
                    break;
                case 1:
                    if (p < b.length()) b.deleteCharAt(p);
                    break;
                case 2:
                    if (p < b.length()) b.setCharAt(p, Character.toUpperCase(b.charAt(p)));
                    break;
                case 3:
                    b.setLength(p);
                    break;
                default:
                    if (p < b.length()) b.setCharAt(p, "0123456789-+: G".charAt(r.nextInt(15)));
            }
        }
        return b.toString();
    }

    public static void main(String[] args) {
        for (int seed = 0; seed < 25; seed++) {
            Random r = new Random(seed);
            for (int k = 0; k < 100; k++) {
                String p = pat(r);
                Locale l = L[r.nextInt(4)];
                TimeZone z = TimeZone.getTimeZone(Z[r.nextInt(Z.length)]);
                Date d = new Date(when(r));
                String id = seed + "/" + k + " " + l + " " + z.getID() + " [" + p + "] " + d.getTime();
                SimpleDateFormat f;
                try {
                    f = new SimpleDateFormat(p, l);
                } catch (Exception e) {
                    System.out.println(id + " " + e);
                    continue;
                }
                f.setTimeZone(z);
                if (r.nextInt(3) == 0) f.setLenient(false);
                f.set2DigitYearStart(new Date(-900000000000L));
                if (r.nextInt(8) == 0) f.setDateFormatSymbols(f.getDateFormatSymbols());
                String s = String.valueOf(t(() -> f.format(d)));
                FieldPosition fp = new FieldPosition(r.nextInt(18));
                t(() -> f.format(d, new StringBuffer("ab"), fp));
                System.out.println(id + " " + s + " " + fp.getBeginIndex() + "-" + fp.getEndIndex());
                if (r.nextInt(6) == 0) {
                    StringBuilder q = new StringBuilder();
                    AttributedCharacterIterator it = f.formatToCharacterIterator(d);
                    for (char c = it.first(); c != AttributedCharacterIterator.DONE; c = it.next()) q.append(c).append(it.getAttributes().keySet());
                    System.out.println(" " + q);
                }
                for (int m = 0; m < 4; m++) {
                    String x = m == 0 ? s : mess(r, s);
                    int st = m == 3 ? r.nextInt(3) : 0;
                    ParsePosition pp = new ParsePosition(st);
                    f.setTimeZone(z);
                    Object o = t(() -> f.parse(x, pp));
                    System.out.println(" [" + x + "]" + st + " " + (o instanceof Date ? ((Date) o).getTime() : o) + " " + pp.getIndex() + " " + pp.getErrorIndex() + " "
                            + f.getTimeZone().getID());
                }
            }
        }
    }
}
