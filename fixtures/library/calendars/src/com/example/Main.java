package com.example;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeMap;

/** What calendars do that are not only moved: limits, names, errors, builders and classes of our own. */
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

    static final Locale[] L = {Locale.ROOT, Locale.US, Locale.UK, Locale.ENGLISH};
    /** The names of a field do not need the date, so they come also when it is wrong. */
    static void wrongDate() {
        Calendar c = new GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.ROOT);
        c.setLenient(false);
        c.clear();
        c.set(Calendar.MILLISECOND, 5000);
        System.out.println(new TreeMap<>(c.getDisplayNames(Calendar.MONTH, Calendar.LONG, Locale.US)));
        try {
            System.out.println(c.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.US));
        } catch (IllegalArgumentException e) {
            System.out.println(e);
        }
    }

    public static void main(String[] args) {
        wrongDate();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        t("ctor", () -> new GregorianCalendar(2020, 1, 30));
        t("ctor5", () -> new GregorianCalendar(2020, 1, 30, 13, 5));
        t("ctor6", () -> new GregorianCalendar(2020, 1, 30, 25, 5, 7));
        t("cl", () -> {
            Calendar c = new GregorianCalendar();
            c.clear();
            return c;
        });
        for (Locale l : L) t("inst " + l, () -> {
            Calendar c = Calendar.getInstance(TimeZone.getTimeZone("GMT+1"), l);
            c.setTimeInMillis(5);
            return c + " " + c.hashCode() + " " + c.getCalendarType() + " " + c.isWeekDateSupported();
        });
        for (int f = 0; f < 17; f++) {
            int k = f;
            t("lim" + f, () -> {
                Calendar c = new GregorianCalendar(2020, 1, 2);
                return c.getMinimum(k) + " " + c.getMaximum(k) + " " + c.getGreatestMinimum(k) + " " + c.getLeastMaximum(k) + " " + c.getActualMinimum(k) + " "
                        + c.getActualMaximum(k);
            });
            t("lim c" + f, () -> {
                Calendar c = new GregorianCalendar(1582, 9, 20);
                return c.getActualMinimum(k) + " " + c.getActualMaximum(k);
            });
            for (long g : new long[] {0, -55000000000000L, 1000000000000L, -12219292800001L}) t("lim " + g + " " + f, () -> {
                GregorianCalendar c = new GregorianCalendar(2020, 1, 2);
                c.setGregorianChange(new Date(g));
                return c.getMinimum(k) + " " + c.getMaximum(k) + " " + c.getGreatestMinimum(k) + " " + c.getLeastMaximum(k) + " " + c.getActualMinimum(k) + " "
                        + c.getActualMaximum(k);
            });
            for (Locale l : L) for (int s : new int[] {0, 1, 2, 4, 0x8001, 0x8002, 0x8004, 3, 5}) t("dn " + k + " " + l + " " + s, () -> {
                StringBuilder b = new StringBuilder();
                for (int m = 0; m < 12; m++) {
                    Calendar c = new GregorianCalendar(m == 3 ? -5 : 2021, m, 1 + m * 2, m * 2 + 1, 0);
                    b.append(c.getDisplayName(k, s, l)).append(',');
                }
                Map<String, Integer> m = new GregorianCalendar(2021, 1, 1).getDisplayNames(k, s, l);
                return b + " " + (m == null ? null : new TreeMap<>(m) + m.getClass().getSimpleName());
            });
        }
        t("dnn", () -> new GregorianCalendar().getDisplayName(2, 1, null));
        t("dnf", () -> new GregorianCalendar().getDisplayName(17, 1, Locale.US));
        t("dnl", () -> {
            Calendar c = new GregorianCalendar(2020, 14, 1);
            c.setLenient(false);
            return c.getDisplayName(2, 1, Locale.US);
        });
        t("nl", () -> {
            Calendar c = new GregorianCalendar(2020, 14, 1);
            c.setLenient(false);
            return c.getTime();
        });
        t("nl2", () -> {
            Calendar c = new GregorianCalendar(2021, 1, 29);
            c.setLenient(false);
            return c.getTime();
        });
        t("nl3", () -> {
            Calendar c = new GregorianCalendar(1582, 9, 7);
            c.setLenient(false);
            return c.getTime();
        });
        t("nl4", () -> {
            Calendar c = new GregorianCalendar(1582, 9, 7);
            return c.getTime() + "" + c;
        });
        t("era", () -> {
            Calendar c = new GregorianCalendar(1582, 9, 7);
            c.set(0, 5);
            return c.getTime();
        });
        t("nl5", () -> {
            Calendar c = new GregorianCalendar(2021, 1, 20);
            c.setLenient(false);
            c.set(7, 9);
            return c.getTime();
        });
        t("nl6", () -> {
            Calendar c = new GregorianCalendar(2021, 1, 20);
            c.set(7, 4);
            c.set(5, 20);
            c.setLenient(false);
            try {
                c.getTime();
            } catch (Exception e) {
                return e + " " + c;
            }
            return c;
        });
        t("add!", () -> {
            new GregorianCalendar().add(15, 1);
            return 0;
        });
        t("add!!", () -> {
            new GregorianCalendar().add(-1, 1);
            return 0;
        });
        t("roll!", () -> {
            new GregorianCalendar().roll(16, 1);
            return 0;
        });
        t("get!", () -> new GregorianCalendar().get(17));
        t("set!", () -> {
            new GregorianCalendar().set(-1, 1);
            return 0;
        });
        t("setb", () -> {
            Calendar c = new GregorianCalendar(2020, 1, 1);
            c.set(-1, 1);
            return 0;
        });
        t("min!", () -> new GregorianCalendar().getMinimum(17));
        t("amax!", () -> new GregorianCalendar().getActualMaximum(17));
        t("isset!", () -> new GregorianCalendar().isSet(17));
        t("time0", () -> {
            new GregorianCalendar().setTime(null);
            return 0;
        });
        t("cmp0", () -> new GregorianCalendar().compareTo(null));
        t("bef", () -> new GregorianCalendar().before("x"));
        t("bef0", () -> new GregorianCalendar().after(null));
        t("eq", () -> new GregorianCalendar(2020, 1, 1).equals(new GregorianCalendar(2020, 0, 32)));
        t("tzs", () -> {
            Calendar c = new GregorianCalendar(2020, 1, 1);
            c.setTimeZone(null);
            return c;
        });
        t("zdt", () -> new GregorianCalendar(1500, 1, 28).toZonedDateTime() + " " + new GregorianCalendar(2020, 1, 28).toZonedDateTime());
        t("from", () -> GregorianCalendar.from(ZonedDateTime.of(2020, 1, 2, 3, 4, 5, 678999999, ZoneId.of("GMT+3"))));
        t("from!", () -> GregorianCalendar.from(ZonedDateTime.of(LocalDateTime.MAX, ZoneOffset.UTC)));
        t("from+", () -> GregorianCalendar.from(ZonedDateTime.of(2020, 1, 2, 3, 4, 5, 6, ZoneOffset.ofHours(3))).getTimeZone().getID());
        t("inst", () -> new GregorianCalendar(2020, 1, 28).toInstant());
        t("wd", () -> {
            GregorianCalendar c = new GregorianCalendar(2020, 1, 28);
            c.setWeekDate(2021, 1, 1);
            return c + " " + c.getWeekYear() + " " + c.getWeeksInWeekYear();
        });
        t("wd!", () -> {
            GregorianCalendar c = new GregorianCalendar(2020, 1, 28);
            c.setWeekDate(2021, 1, 8);
            return c;
        });
        t("wdl", () -> {
            GregorianCalendar c = new GregorianCalendar(2020, 1, 28);
            c.setLenient(false);
            c.setWeekDate(2021, 60, 1);
            return c;
        });
        t("leap", () -> {
            GregorianCalendar c = new GregorianCalendar();
            return c.isLeapYear(1500) + " " + c.isLeapYear(1900) + " " + c.isLeapYear(-4) + " " + c.isLeapYear(-3) + " " + c.isLeapYear(0) + c.isLeapYear(1582)
                    + c.isLeapYear(1700);
        });
        t("chg", () -> new GregorianCalendar().getGregorianChange().getTime() + " " + new GregorianCalendar(2020, 1, 1).equals(""));
        t("cl", () -> {
            Calendar c = new GregorianCalendar(2020, 1, 1);
            Calendar d = (Calendar) c.clone();
            d.set(1, 5);
            d.getTimeZone().setRawOffset(5);
            return c.get(1) + " " + d.get(1) + " " + c.getTimeZone().getRawOffset() + TimeZone.getDefault().getRawOffset();
        });
        t("b", () -> new Calendar.Builder().setDate(2020, 1, 3).build());
        t("b0", () -> new Calendar.Builder().build());
        t("bi", () -> new Calendar.Builder().setInstant(5).setTimeZone(TimeZone.getTimeZone("GMT+2")).setLenient(false).setLocale(Locale.UK).build());
        t("bid", () -> new Calendar.Builder().setInstant(new Date(7)).build().getTimeInMillis());
        t("bis", () -> new Calendar.Builder().setInstant(5).set(1, 5));
        t("bis2", () -> new Calendar.Builder().set(1, 5).setInstant(5));
        t("bf", () -> new Calendar.Builder().setFields(1, 2020, 2, 5, 5, 6).build());
        t("bf!", () -> new Calendar.Builder().setFields(1, 2020, 2));
        t("bf!!", () -> new Calendar.Builder().setFields(17, 2020));
        t("bs!", () -> new Calendar.Builder().set(17, 2020));
        t("bw", () -> new Calendar.Builder().setWeekDate(2020, 3, 4).build());
        t("bw!", () -> new Calendar.Builder().setWeekDate(2020, 3, 9).build());
        t("bw2", () -> new Calendar.Builder().setWeekDate(2020, 3, 4).setDate(2020, 5, 5).build());
        t("bt", () -> new Calendar.Builder().setDate(2020, 5, 5).setTimeOfDay(1, 2, 3).build());
        t("bt4", () -> new Calendar.Builder().setDate(2020, 5, 5).setTimeOfDay(1, 2, 3, 4).setWeekDefinition(3, 5).build());
        t("bdef", () -> new Calendar.Builder().setWeekDefinition(8, 5));
        t("bdef2", () -> new Calendar.Builder().setWeekDefinition(1, 0));
        for (String s : new String[] {"gregorian", "gregory", "iso8601", "x"}) t("bc " + s, () -> new Calendar.Builder().setCalendarType(s).setDate(2020, 1, 3).build());
        t("bcc", () -> new Calendar.Builder().setCalendarType("iso8601").setCalendarType("gregory"));
        t("bcn", () -> new Calendar.Builder().setCalendarType(null));
        t("bcg", () -> new Calendar.Builder().setCalendarType("gregory").setCalendarType("gregorian").build().getCalendarType());
        t("biso", () -> new Calendar.Builder().setCalendarType("iso8601").setDate(1500, 1, 1).build());
        t("bnl", () -> new Calendar.Builder().setDate(2020, 1, 30).setLenient(false).build());
        t("btn", () -> new Calendar.Builder().setTimeZone(null));
        t("bln", () -> new Calendar.Builder().setLocale(null));
        t("bwt", () -> new Calendar.Builder().setWeekDate(2020, 3, 4).setTimeOfDay(5, 6, 7, 8).setLocale(Locale.UK).build());
        t("bany", () -> new Calendar.Builder().set(6, 100).set(10, 5).set(9, 1).build());
        t("max", () -> {
            Calendar c = new GregorianCalendar();
            c.setTimeInMillis(Long.MAX_VALUE);
            return c;
        });
        t("min", () -> {
            Calendar c = new GregorianCalendar();
            c.setTimeInMillis(Long.MIN_VALUE);
            return c;
        });
        t("sub", () -> new Sub().toString());
        t("sub2", () -> {
            Sub s = new Sub();
            s.set(1, 5);
            return s.getTimeInMillis() + " " + s.get(3) + " " + s + s.hashCode();
        });
        t("subr", () -> {
            Sub s = new Sub();
            s.roll(1, 3);
            return s.log;
        });
        t("subw", () -> new Sub().getWeekYear());
        t("subs", () -> {
            new Sub().setWeekDate(1, 1, 1);
            return 0;
        });
        t("subww", () -> new Sub().getWeeksInWeekYear() + new Sub().getCalendarType() + new Sub().isWeekDateSupported());
        t("suba", () -> new Sub().getActualMaximum(5) + " " + new Sub().getActualMinimum(5) + " " + new Sub().getDisplayName(2, 2, Locale.US));
    }

    static class Sub extends Calendar {
        String log = "";
        protected void computeTime() {
            log += "T";
            time = 77;
        }
        protected void computeFields() {
            log += "F";
            for (int i = 0; i < 17; i++) if (!isSet[i]) {
                fields[i] = 1;
                isSet[i] = true;
            }
        }
        public void add(int f, int n) {
            log += "a" + n;
        }
        public void roll(int f, boolean u) {
            log += "r" + u;
        }
        public int getMinimum(int f) {
            return 1;
        }
        public int getMaximum(int f) {
            return 9;
        }
        public int getGreatestMinimum(int f) {
            return 2;
        }
        public int getLeastMaximum(int f) {
            return 5;
        }
    }
}
