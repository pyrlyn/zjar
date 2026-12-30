package com.example;

import java.time.Instant;
import java.util.Date;
import java.util.TimeZone;

/** Dates, and the texts that they come from. */
@SuppressWarnings("deprecation")
public class Main {
    interface F {
        Object f() throws Exception;
    }

    static void t(String n, F f) {
        try {
            System.out.println(n + " = " + f.f());
        } catch (Throwable e) {
            System.out.println(n + " ! " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Kiev"));
        for (String s : new String[] {"Sat, 12 Aug 1995 13:30:00 GMT", "Sat, 12 Aug 1995 13:30:00", "12 Aug 1995", "Aug 12, 1995", "8/12/1995", "8/12/95", "8/12/25", "8/12/50",
                "8/12/47", "8/12/46", "12/8/1995 5:06 pm", "1995/8/12", "Mon Aug 12 05:06:07 EST 1995", "Sat, 12 Aug 1995 13:30:00 GMT+0430", "Sat, 12 Aug 1995 13:30:00 GMT-5",
                "Sat, 12 Aug 1995 13:30:00 +0100", "Sat, 12 Aug 1995 13:30 PDT", "jan 1 2000 12:00 am", "jan 1 2000 12:00 pm", "jan 1 2000 13:00 pm", "jan 1 2000 0:00 am",
                "j 1 2000", "m 1 2000", "ma 1 2000", "january 1 99", "jan 1 100", "jan 1 1000", "", "x", "1", "1 2 3", "(comment) jan (x(y)z) 1 2000", "2000 jan 1 10:11:12.5",
                "2000 jan 1 10:11:60", "2000 jan 1 25:00", "jan 32 2000", "jan 0 2000", "2000-01-01", "2000-01-01 10:00", "1/1/2000 10", "jan 1 2000 10:00 UTC",
                "jan 1 2000 10:00 UT", "jan 1 2000 10:00 Z", "jan 1 2000 10:00 A", "mon jan 1 2000", "t jan 1 2000", "jan 1 2000 10:00 GMT+1:30", "jan 1 2000 10:00-0800",
                "Feb 29 2001", "jan 1 2000 10:00:00:00", "jan 1,2000", "13/13/2000", "jan feb 2000 1", "5 6 jan 2000", "jan 1 2000 am", "jan 1 -5", "dec 31 1969 23:59:59 gmt",
                "2 march 2000 1:2:3 CDT", "jan\t1\n2000", "janx 1 2000", "jan 1 2000 10:00 GMT+25", "jan 1 2000 10:00 + 100", "99 jan 1", "1 jan 2 2000"}) t("[" + s + "]",
                () -> Date.parse(s));
        t("nullp", () -> Date.parse(null));
        t("d", () -> new Date("jan 1 2000"));
        t("d!", () -> new Date("q"));
        for (long l : new long[] {0, -1, -12219292800000L, -12219292800001L, 1700000000000L, 1720000000123L, -62135769600000L, -62135769600001L, -99999999999999L,
                Long.MAX_VALUE, Long.MIN_VALUE, 253402300800000L, -3000000000000L, 4133980800000L * 2}) t("" + l, () -> {
            Date d = new Date(l);
            return d + "|" + d.toGMTString() + "|" + d.toLocaleString() + "|" + d.getYear() + " " + d.getMonth() + " " + d.getDate() + " " + d.getDay() + " " + d.getHours()
                    + " " + d.getMinutes() + " " + d.getSeconds() + " " + d.getTimezoneOffset() + " " + d.hashCode();
        });
        t("utc", () -> Date.UTC(100, 1, 30, 25, 61, -5) + " " + Date.UTC(-400, 14, 1, 0, 0, 0) + " " + Date.UTC(0, -3, 1, 0, 0, 0) + " " + Date.UTC(-318, 9, 10, 0, 0, 0));
        t("c", () -> new Date(100, 1, 30, 25, 61, -5) + " " + new Date(-318, 9, 10) + " " + new Date(124, 2, 31, 2, 30) + " " + new Date(124, 9, 27, 2, 30) + " "
                + new Date(124, -5, 300));
        for (int i = 0; i < 6; i++) {
            int k = i;
            t("set" + i, () -> {
                Date d = new Date(1711849800000L);
                switch (k) {
                    case 0:
                        d.setYear(99);
                        break;
                    case 1:
                        d.setMonth(1);
                        break;
                    case 2:
                        d.setDate(0);
                        break;
                    case 3:
                        d.setHours(2);
                        break;
                    case 4:
                        d.setMinutes(75);
                        break;
                    default:
                        d.setSeconds(-3);
                }
                return d + " " + d.getTime();
            });
        }
        t("set7", () -> {
            Date d = new Date(1711849800123L);
            d.setMonth(1);
            d.setMonth(14);
            d.setYear(-319);
            d.setDate(12);
            d.setHours(-5);
            return d + " " + d.getTime();
        });
        t("i", () -> Date.from(Instant.ofEpochSecond(-5, 999999999)).getTime() + " " + new Date(-5).toInstant());
        t("i!", () -> Date.from(Instant.MAX));
        t("cmp", () -> new Date(5).compareTo(new Date(6)) + " " + new Date(5).equals(new Date(5)) + new Date(5).before(new Date(6)) + new Date(5).after(null));
        t("eq", () -> new Date(5).equals(null));
        t("cl", () -> {
            Date d = new Date(5);
            Date e = (Date) d.clone();
            e.setTime(6);
            return d.getTime() + " " + e.getTime();
        });
        t("cln", () -> {
            Date d = new Date(100, 1, 1);
            d.setMonth(3);
            Date e = (Date) d.clone();
            e.setMonth(5);
            return d + " " + e;
        });
    }
}
