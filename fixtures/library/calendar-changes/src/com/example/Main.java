package com.example;

import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.Random;
import java.util.TimeZone;

/** Random changes of calendars in many time zones, also in the years around the change to the Gregorian calendar. */
public class Main {
    static Random r;
    static int n(int...v) {
        return v[r.nextInt(v.length)];
    }

    static String s(Calendar c) {
        String t = c.toString();
        return t.substring(t.indexOf("[time"), t.indexOf(",zone=")).replace("areFieldsSet", "aF").replace("areAllFieldsSet", "aA") + " " + t.substring(t.indexOf(",firstDay")
                + 15).replace("minimalDaysInFirstWeek", "md").replaceAll("[A-Z_]+=", "");
    }

    static final String[] Z = {"UTC", "Europe/Paris", "America/New_York", "Asia/Tokyo", "GMT-5", "Pacific/Apia", "Australia/Lord_Howe", "Africa/Windhoek", "America/Sao_Paulo"};
    static int val(int f) {
        if (r.nextInt(12) == 0) return n(-1, 0, 1, -100, 1000, -40, 70, 400);
        switch (f) {
            case 0:
                return n(0, 1, 1, 1, 2);
            case 1:
                return n(1581, 1582, 1583, 1900, 1970, 2000, 2020, 2021, 2024, 1, 2, 1500 + r.nextInt(600), 1500 + r.nextInt(600), r.nextInt(3000));
            case 2:
                return r.nextInt(12);
            case 3:
                return 1 + r.nextInt(53);
            case 4:
                return r.nextInt(7);
            case 5:
                return 1 + r.nextInt(31);
            case 6:
                return 1 + r.nextInt(366);
            case 7:
                return 1 + r.nextInt(7);
            case 8:
                return r.nextInt(12) - 5;
            case 9:
                return r.nextInt(2);
            case 10:
                return r.nextInt(12);
            case 11:
                return r.nextInt(24);
            case 12:
            case 13:
                return r.nextInt(60);
            case 14:
                return r.nextInt(1000);
            case 15:
                return n(0, 3600000, -18000000, 1800000);
            default:
                return n(0, 3600000);
        }
    }

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        for (int i = 0; i < 400; i++) {
            r = new Random(i);
            StringBuilder b = new StringBuilder("#" + i);
            GregorianCalendar c = r.nextInt(3) == 0 ? new GregorianCalendar(val(1), val(2), val(5), val(11),
                    val(12)) : new GregorianCalendar(TimeZone.getTimeZone(Z[r.nextInt(Z.length)]), r.nextBoolean() ? Locale.UK : Locale.US);
            if (r.nextBoolean()) c.setTimeInMillis(r.nextInt(3) == 0 ? -12219292800000L + (long)((r.nextDouble() - .5) * 9e10) : (long)((r.nextDouble() - .4) * 2e13));
            else c.clear();
            if (i >= 200) c.setGregorianChange(new Date(n(0, 1, 2, 3) == 0 ? 0 : (long)((r.nextDouble() - .4) * 2e13)));
            for (int k = 0; k < 14; k++) {
                int op = r.nextInt(30), f = r.nextInt(17);
                String o = "";
                try {
                    if (op < 9) {
                        int v = val(f);
                        o = "set " + f + " " + v;
                        c.set(f, v);
                    } else if (op < 12) {
                        int v = r.nextInt(4) == 0 ? r.nextInt(2000) - 1000 : r.nextInt(9) - 4;
                        o = "add " + f + " " + v;
                        c.add(f, v);
                    } else if (op < 16) {
                        int v = r.nextInt(4) == 0 ? r.nextInt(2000) - 1000 : r.nextInt(9) - 4;
                        o = "roll " + f + " " + v;
                        c.roll(f, v);
                    } else if (op < 18) {
                        o = "get " + f;
                        o += " =" + c.get(f);
                    } else if (op == 18) {
                        o = "time";
                        o += c.getTimeInMillis();
                    } else if (op <= 20) {
                        o = "amax " + f;
                        o += "=" + c.getActualMaximum(f) + " " + c.getActualMinimum(f);
                    } else if (op == 21) {
                        o = "clear " + f;
                        c.clear(f);
                    } else if (op == 22) {
                        boolean l = r.nextInt(3) > 0;
                        o = "len " + l;
                        c.setLenient(l);
                    } else if (op == 23) {
                        int v = 1 + r.nextInt(7);
                        o = "fdow " + v;
                        c.setFirstDayOfWeek(v);
                    } else if (op == 24) {
                        int v = 1 + r.nextInt(7);
                        o = "md " + v;
                        c.setMinimalDaysInFirstWeek(v);
                    } else if (op == 25) {
                        String z = Z[r.nextInt(Z.length)];
                        o = "tz " + z;
                        c.setTimeZone(TimeZone.getTimeZone(z));
                    } else if (op == 26) {
                        o = "wy";
                        o += "=" + c.getWeekYear() + " " + c.getWeeksInWeekYear();
                    } else if (op == 27) {
                        int y = val(1), w = val(3), d = val(7);
                        o = "swd " + y + " " + w + " " + d;
                        c.setWeekDate(y, w, d);
                    } else if (op == 28) {
                        o = "set3";
                        c.set(val(1), val(2), val(5));
                    } else {
                        o = "cl";
                        GregorianCalendar d = (GregorianCalendar) c.clone();
                        o += c.equals(d) + " " + c.compareTo(d) + c.isLeapYear(val(1));
                        c = d;
                    }
                } catch (Exception e) {
                    o += " !" + e.getClass().getSimpleName() + ":" + e.getMessage();
                }
                b.append("\n#").append(i).append('.').append(k).append(' ').append(o).append("  ").append(s(c));
            }
            System.out.println(b);
        }
    }
}
