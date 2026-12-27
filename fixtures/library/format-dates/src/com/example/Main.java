package com.example;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.MonthDay;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalField;
import java.time.temporal.TemporalQuery;
import java.time.temporal.UnsupportedTemporalTypeException;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;

/** Dates and times in formats, and what a format asks for. */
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

    static final String ALL = "HIklMSLNpzZsQBbhAaCYyjmdeRTrDFc";
    /** Shows what a format asks for. */
    static class Asked implements TemporalAccessor {
        final StringBuilder log = new StringBuilder();
        final TemporalAccessor of;
        final TemporalField no;
        Asked(TemporalAccessor of, TemporalField no) {
            this.of = of;
            this.no = no;
        }
        public boolean isSupported(TemporalField f) {
            log.append(" ?").append(f);
            return f != no && of.isSupported(f);
        }
        public long getLong(TemporalField f) {
            log.append(' ').append(f);
            if (f == no) throw new UnsupportedTemporalTypeException("no " + f);
            return of.getLong(f);
        }
        public < R > R query(TemporalQuery<R> q) {
            log.append(" q");
            return of.query(q);
        }
    }

    public static void main(String[] args) {
        Locale[] ls = {null, Locale.ROOT, Locale.US, Locale.UK, Locale.ENGLISH};
        for (String z : new String[] {"UTC", "Europe/Paris", "America/New_York", "Asia/Kolkata", "GMT-03:30", "Asia/Tokyo"}) {
            TimeZone.setDefault(TimeZone.getTimeZone(z));
            for (long l : new long[] {0, -1, 1700000000123L, 1720000000999L, -12219292800000L, -12219292800001L, -12200000000000L, -62135769600001L, -99999999999999L,
                    253402300800000L, 951782400000L}) for (int i = 0; i < ALL.length(); i++) {
                char c = ALL.charAt(i);
                GregorianCalendar g = new GregorianCalendar(TimeZone.getTimeZone("Europe/London"));
                g.setTimeInMillis(l);
                System.out.println(z + l + c + String.format("|%t" + c + "|%T" + c + "|%12t" + c + "|%-12T" + c + "|", l, new Date(l), g, l));
            }
        }
        long l = 1700000000123L;
        for (Locale o : ls) for (int i = 0; i < ALL.length(); i++) {
            char c = ALL.charAt(i);
            for (int m = 0; m < 12; m++) System.out.println(o + " " + c + m + String.format(o, "|%t" + c + "|%<T" + c, l + m * 2700000000L));
        }
        Object[] o = {LocalDate.of(2024, 2, 29), LocalTime.of(0, 5, 6, 789012345), LocalDateTime.of(1500, 3, 1, 12, 0), ZonedDateTime.of(2024, 7, 1, 23, 59, 58, 7,
                ZoneId.of("Europe/Paris")), OffsetDateTime.of(-5, 1, 1, 1, 1, 1, 1, ZoneOffset.ofHoursMinutes(-3, -30)), Instant.ofEpochMilli(l), Year.of(5), YearMonth.of(2020,
                5), MonthDay.of(1, 2), DayOfWeek.MONDAY, Month.MAY, OffsetTime.of(1, 2, 3, 4, ZoneOffset.ofTotalSeconds(-5)),
                DateTimeFormatter.ofPattern("hh a").parse("05 PM"), ZonedDateTime.of(2024, 1, 1, 1, 1, 1, 0, ZoneId.of("GMT+3")), ZonedDateTime.of(2024, 1, 1, 1, 1, 1, 0,
                ZoneId.of("EST5EDT"))};
        for (Object x : o) for (int i = 0; i < ALL.length(); i++) {
            char c = ALL.charAt(i);
            t(x + " " + c, () -> String.format("%t" + c + "|%<T" + c, x));
        }
        for (int i = 0; i < ALL.length(); i++) {
            char c = ALL.charAt(i);
            for (TemporalField no : new TemporalField[] {null, ChronoField.NANO_OF_SECOND, ChronoField.INSTANT_SECONDS, ChronoField.DAY_OF_MONTH, ChronoField.MINUTE_OF_HOUR}) {
                Asked q = new Asked(ZonedDateTime.of(2024, 7, 1, 23, 59, 58, 7, ZoneId.of("Europe/Paris")), no);
                t("asked " + c + no, () -> String.format("%t" + c, q));
                System.out.println(q.log);
            }
        }
        for (Object x : new Object[] {null, 5, "x", (short) 5, new Object[0].length, 1.5, 'c'}) for (char c : new char[] {'Y', 'b', 'h', 'c', 's', 'n'}) {
            t(x + " " + c, () -> String.format("%t" + c + "|%<9T" + c, x));
        }
        for (String s : new String[] {"%tb %<tB %tY", "%2$tb %1$tb", "%.3tY", "%-tY", "%-5tY|", "%05tY", "%#tY", "%tq", "%t", "%tY%", "%,tY"}) t(s, () -> String.format(s, l, l
                + 99999999999L, 5L));
        GregorianCalendar u = new GregorianCalendar(2020, 1, 30);
        u.setLenient(false);
        t("lenient", () -> String.format("%tF", u));
        t("still", () -> u.isLenient());
        t("sub", () -> String.format("%tQ %<tY", new Date(5) {
            public long getTime() {
                return 1720000000999L;
            }
        }));
        System.out.printf("%tF %<tT%n", new Date(l));
        t("big", () -> String.format("%tF %tF", Long.MAX_VALUE, Long.MIN_VALUE));
        t("max", () -> String.format("%tF %<tY", LocalDate.MAX));
    }
}
