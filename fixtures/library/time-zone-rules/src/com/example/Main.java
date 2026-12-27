package com.example;

import java.time.ZoneId;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.SimpleTimeZone;
import java.util.TimeZone;

/** What time zones accept and refuse, and how copies and defaults behave. */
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
        t("m", () -> new SimpleTimeZone(0, "x", 12, 1, 0, 0, 1, 1, 0, 0));
        t("m-", () -> new SimpleTimeZone(0, "x", -1, 1, 0, 0, 1, 1, 0, 0));
        t("d", () -> new SimpleTimeZone(0, "x", 1, 30, 0, 0, 1, 1, 0, 0));
        t("d32", () -> new SimpleTimeZone(0, "x", 0, 32, 0, 0, 1, 1, 0, 0));
        t("dow", () -> new SimpleTimeZone(0, "x", 1, 1, 8, 0, 1, 1, 0, 0));
        t("dow-", () -> new SimpleTimeZone(0, "x", 1, 1, -8, 0, 1, 1, 0, 0));
        t("dim", () -> new SimpleTimeZone(0, "x", 1, 6, 1, 0, 1, 1, 0, 0));
        t("dim-", () -> new SimpleTimeZone(0, "x", 1, -6, 1, 0, 1, 1, 0, 0));
        t("time", () -> new SimpleTimeZone(0, "x", 1, 1, 1, 86400001, 1, 1, 0, 0));
        t("time24", () -> new SimpleTimeZone(0, "x", 1, 1, 1, 86400000, 1, 1, 0, 0));
        t("time-", () -> new SimpleTimeZone(0, "x", 1, 1, 1, -1, 1, 1, 0, 0));
        t("mode", () -> new SimpleTimeZone(0, "x", 1, 1, 1, 0, 3, 1, 1, 0, 0, 0, 3600000));
        t("sav", () -> new SimpleTimeZone(0, "x", 1, 1, 1, 0, 0, 1, 1, 0, 0, 0, 0));
        t("emode", () -> new SimpleTimeZone(0, "x", 1, 1, 1, 0, 0, 1, 1, 0, 0, 7, 1));
        t("day0", () -> new SimpleTimeZone(0, "x", 1, 0, 0, 0, 1, 1, 0, 0));
        t("day0both", () -> new SimpleTimeZone(0, "x", 1, 0, 0, 0, 1, 0, 0, 0));
        t("neg", () -> new SimpleTimeZone(0, "x", 1, -5, 0, 0, 1, 1, 0, 0));
        t("nullid", () -> new SimpleTimeZone(0, null));
        t("em", () -> new SimpleTimeZone(0, "x", 1, 1, 0, 0, 12, 1, 0, 0));
        t("ed", () -> new SimpleTimeZone(0, "x", 1, 1, 0, 0, 1, 31, 0, 0));
        t("edow", () -> new SimpleTimeZone(0, "x", 1, 1, 0, 0, 1, 1, 9, 0));
        t("et", () -> new SimpleTimeZone(0, "x", 1, 1, 0, 0, 1, 1, 0, -9));
        t("edim", () -> new SimpleTimeZone(0, "x", 1, 1, 0, 0, 1, 7, 1, 0));
        t("ge", () -> new SimpleTimeZone(0, "x", 1, 1, -1, 0, 1, -25, -1, 0));
        t("ge31", () -> new SimpleTimeZone(0, "x", 1, 31, -1, 0, 1, -25, -1, 0));
        SimpleTimeZone s = new SimpleTimeZone(3600000, "X", 2, -1, 1, 7200000, 9, -1, 1, 7200000);
        t("s", () -> s + " " + s.hashCode() + " " + s.getDSTSavings() + " " + s.useDaylightTime() + s.observesDaylightTime());
        t("s0", () -> {
            SimpleTimeZone z = new SimpleTimeZone(3600000, "X");
            return z + " " + z.hashCode() + " " + z.getDSTSavings() + z.observesDaylightTime();
        });
        t("savs", () -> {
            SimpleTimeZone z = new SimpleTimeZone(3600000, "X");
            z.setDSTSavings(5);
            return z + " " + z.getDSTSavings();
        });
        t("savs0", () -> {
            SimpleTimeZone z = new SimpleTimeZone(3600000, "X");
            z.setDSTSavings(0);
            return z;
        });
        t("sr", () -> {
            SimpleTimeZone z = new SimpleTimeZone(3600000, "X");
            z.setStartRule(2, 8, 1, 0, true);
            return z + " " + z.getOffset(1e12 < 0 ? 0 : 1700000000000L);
        });
        t("sr2", () -> {
            SimpleTimeZone z = new SimpleTimeZone(3600000, "X");
            z.setStartRule(2, 8, 1, 0, false);
            z.setEndRule(3, 9, 5);
            z.setStartYear(1990);
            return z + " " + z.hashCode();
        });
        t("sr3", () -> {
            SimpleTimeZone z = new SimpleTimeZone(3600000, "X");
            z.setStartRule(2, 8, 1);
            z.setEndRule(3, 2, 3, 77);
            return z;
        });
        for (int[] v : new int[][] {{2, 2000, 1, 1, 1, 0}, {1, 2000, 12, 1, 1, 0}, {1, 2000, -1, 1, 1, 0}, {1, 2000, 1, 0, 1, 0}, {1, 2000, 1, 30, 1, 0}, {1, 2000, 1, 29, 1,
                0}, {1, 2001, 1, 29, 1, 0}, {1, 2000, 1, 1, 0, 0}, {1, 2000, 1, 1, 8, 0}, {1, 2000, 1, 1, 1, -1}, {1, 2000, 1, 1, 1, 86400000}, {0, 1, 1, 29, 1, 0}, {1, 0, 1,
                1, 1, 1}, {1, 2000, 6, 1, 1, 5}, {-1, 3, 3, 3, 3, 3}, {0, 0, 1, 1, 1, 1}, {1, -5, 6, 1, 1, 1}, {0, -5, 6, 1, 1, 1}}) for (TimeZone z : new TimeZone[] {s,
                TimeZone.getTimeZone("Europe/Paris"), TimeZone.getTimeZone("UTC")}) t(z.getID() + Arrays.toString(v), () -> z.getOffset(v[0], v[1], v[2], v[3], v[4], v[5]));
        TimeZone p = TimeZone.getTimeZone("Europe/Paris");
        t("setraw", () -> {
            TimeZone z = (TimeZone) p.clone();
            z.setRawOffset(0);
            return z + " " + z.getOffset(0) + " " + z.getOffset(1720000000000L) + z.equals(p) + z.hasSameRules(p) + " " + z.getRawOffset() + " " + z.getOffset(1, 1999, 0, 1, 1,
                    0) + z.useDaylightTime() + z.getDSTSavings() + z.inDaylightTime(new Date(1720000000000L));
        });
        t("setid", () -> {
            TimeZone z = (TimeZone) p.clone();
            z.setID("Asia/Tokyo");
            return z + " " + z.getOffset(0) + " " + z.toZoneId() + z.equals(p) + z.hasSameRules(p) + z.getDisplayName();
        });
        t("setnull", () -> {
            TimeZone z = (TimeZone) p.clone();
            z.setID(null);
            return z;
        });
        t("h", () -> TimeZone.getTimeZone("UTC").hashCode() + " " + TimeZone.getTimeZone("GMT+3").hashCode() + " " + TimeZone.getTimeZone("Asia/Tokyo").getRawOffset() + " "
                + TimeZone.getTimeZone("EST").hashCode());
        t("same", () -> TimeZone.getTimeZone("Europe/Paris").hasSameRules(TimeZone.getTimeZone("Europe/Monaco")) + " "
                + TimeZone.getTimeZone("Europe/Paris").hasSameRules(TimeZone.getTimeZone("ECT"))
                + TimeZone.getTimeZone("Europe/Paris").equals(TimeZone.getTimeZone("Europe/Paris")) + TimeZone.getTimeZone("UTC").equals(TimeZone.getTimeZone("GMT"))
                + TimeZone.getTimeZone("UTC").hasSameRules(TimeZone.getTimeZone("GMT")) + TimeZone.getTimeZone("UTC").hasSameRules(new SimpleTimeZone(0, "UTC"))
                + TimeZone.getTimeZone("Europe/Paris").hasSameRules(s) + new SimpleTimeZone(0, "UTC").hasSameRules(TimeZone.getTimeZone("GMT")) + p.hasSameRules(null)
                + s.hasSameRules(null) + TimeZone.getTimeZone("Europe/Paris").hasSameRules(TimeZone.getTimeZone("Europe/Berlin")));
        for (String id : new String[] {"Europe/Paris", "GMT+3", "GMT-03:30", "UTC", "GMT", "Etc/GMT+3", "EST", "PST", "Asia/Tokyo", "Etc/UTC", "Zulu", "Europe/London", "GMT0",
                "Asia/Kolkata", "ECT", "SystemV/PST8"}) for (Locale l : new Locale[] {Locale.ROOT, Locale.US, Locale.UK}) t(id + " " + l, () -> {
            TimeZone z = TimeZone.getTimeZone(id);
            return z.getDisplayName(false, 0, l) + "|" + z.getDisplayName(true, 0, l) + "|" + z.getDisplayName(false, 1, l) + "|" + z.getDisplayName(true, 1, l);
        });
        t("sn", () -> s.getDisplayName() + "|" + s.getDisplayName(true, 0) + "|" + new SimpleTimeZone(5000, "Europe/Paris").getDisplayName() + "|"
                + new SimpleTimeZone(-12345678, "Q").getDisplayName(false, 0) + "|" + new SimpleTimeZone(3600000, "Q", 1, 1, 0, 0, 2, 1, 0, 0, 1800000).getDisplayName(true, 1));
        t("style", () -> p.getDisplayName(false, 2));
        t("gnull", () -> TimeZone.getTimeZone((String) null));
        t("gz", () -> TimeZone.getTimeZone((ZoneId) null));
        t("ind", () -> p.inDaylightTime(null));
        t("avail", () -> TimeZone.getAvailableIDs(77).length);
        TimeZone u = new TimeZone() {
            public int getOffset(int e, int y, int m, int d, int w, int ms) {
                return 7;
            }
            public void setRawOffset(int o) {
            }
            public int getRawOffset() {
                return 60000;
            }
            public boolean useDaylightTime() {
                return true;
            }
            public boolean inDaylightTime(Date d) {
                return d.getTime() > 0;
            }
        };
        t("u", () -> u.getID() + " " + u.getOffset(0) + " " + u.getOffset(5) + " " + u.getDSTSavings() + u.observesDaylightTime() + " " + u.hasSameRules(p) + u.equals(u.clone()));
        t("uz", () -> u.toZoneId());
        u.setID("W");
        t("uid", () -> u.getDisplayName() + u.getDisplayName(true, 0));
        t("uz", () -> u.toZoneId());
        u.setID("Asia/Tokyo");
        t("uz", () -> u.toZoneId() + u.getDisplayName());
        t("sid", () -> new SimpleTimeZone(5000, "q").toZoneId());
        t("sid", () -> new SimpleTimeZone(3600000, "Europe/Paris").toZoneId());
        t("sid", () -> new SimpleTimeZone(5001, "GMT+3").toZoneId());
        t("sid", () -> new SimpleTimeZone(5001, "PST").toZoneId());
        t("sid", () -> new SimpleTimeZone(5001, "").toZoneId());
        t("def", () -> {
            TimeZone d = TimeZone.getDefault();
            String r = d.getID() + (d == TimeZone.getDefault()) + d.equals(TimeZone.getDefault());
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"));
            r += TimeZone.getDefault().getID() + ZoneId.systemDefault();
            TimeZone q = TimeZone.getTimeZone("PST");
            TimeZone.setDefault(q);
            q.setID("zz");
            r += TimeZone.getDefault().getID() + ZoneId.systemDefault();
            System.setProperty("user.timezone", "Asia/Kolkata");
            r += TimeZone.getDefault().getID();
            TimeZone.setDefault(null);
            r += TimeZone.getDefault().getID() + ZoneId.systemDefault();
            return r;
        });
        t("sg", () -> {
            ZoneId z = ZoneId.of("Asia/Tokyo");
            return TimeZone.getTimeZone("Asia/Tokyo").toZoneId() == z;
        });
    }
}
