package com.example;

import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.Random;
import java.util.TimeZone;

/** The names and the offsets of every time zone. */
public class Main {
    static void names() {
        for (int o : new int[] {0, 3600000, -18000000, -25200000, 19800000, 1}) System.out.println(o + Arrays.toString(TimeZone.getAvailableIDs(o)));
        for (String id : TimeZone.getAvailableIDs()) for (Locale l : new Locale[] {Locale.ROOT, Locale.US, Locale.UK}) {
            TimeZone z = TimeZone.getTimeZone(id);
            System.out.println(id + " " + l + "=" + z.getDisplayName(false, 0, l) + "|" + z.getDisplayName(true, 0, l) + "|" + z.getDisplayName(false, 1, l) + "|"
                    + z.getDisplayName(true, 1, l));
        }
        for (String id : TimeZone.getAvailableIDs()) {
            TimeZone z = TimeZone.getTimeZone(id);
            System.out.println(z + " " + z.getDSTSavings() + z.observesDaylightTime() + z.useDaylightTime() + " " + z.toZoneId());
        }
    }

    public static void main(String[] args) {
        names();
        offsets();
    }

    static void offsets() {
        Random r = new Random(3);
        for (String id : TimeZone.getAvailableIDs()) {
            TimeZone z = TimeZone.getTimeZone(id);
            TimeZone.setDefault(z);
            long h = 0;
            StringBuilder b = new StringBuilder(id);
            for (int i = 0; i < 200; i++) {
                long t = i % 2 == 0 ? -2300000000000L + (long)(r.nextDouble() * 6.9e12) : (long)((r.nextDouble() - .5) * 3e13);
                h = h * 31 + z.getOffset(t);
                h = h * 31 + (z.inDaylightTime(new Date(t)) ? 1 : 0);
                h = h * 31 + z.getOffset(1, 1800 + r.nextInt(400), r.nextInt(12), 1 + r.nextInt(28), 1, r.nextInt(86400000));
                if (i % 100 == 99) b.append(' ').append(h);
            }
            System.out.println(b);
        }
    }
}
