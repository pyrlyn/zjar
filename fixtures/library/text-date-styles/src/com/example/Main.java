package com.example;

import java.text.DateFormat;
import java.text.DateFormatSymbols;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;

/** Styles and words of date formats, and what they refuse. */
public class Main {
    static void p(String n, java.util.concurrent.Callable<Object> c) {
        try {
            Object o = c.call();
            System.out.println(n + ": " + (o instanceof Object[] ? Arrays.deepToString((Object[]) o) : o));
        } catch (Throwable e) {
            System.out.println(n + ": " + e);
        }
    }

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
        Date d = new Date(1234567890123L);
        for (Locale l : new Locale[] {Locale.ROOT, Locale.ENGLISH, Locale.US, Locale.UK}) {
            for (int i = 0; i < 4; i++) {
                int s = i;
                p(l + " d" + i, () -> ((SimpleDateFormat) DateFormat.getDateInstance(s, l)).toPattern() + " " + DateFormat.getDateInstance(s, l).format(d));
                p(l + " t" + i, () -> DateFormat.getTimeInstance(s, l).format(d));
                for (int j = 0; j < 4; j++) {
                    int u = j;
                    p(l + " dt" + i + j, () -> DateFormat.getDateTimeInstance(s, u, l).format(d));
                    p(l + "r", () -> DateFormat.getDateTimeInstance(s, u, l).parse(DateFormat.getDateTimeInstance(s, u, l).format(d)).getTime());
                }
            }
            DateFormatSymbols y = new DateFormatSymbols(l);
            p("eras", () -> y.getEras());
            p("m", () -> y.getMonths());
            p("sm", () -> y.getShortMonths());
            p("w", () -> y.getWeekdays());
            p("sw", () -> y.getShortWeekdays());
            p("ap", () -> y.getAmPmStrings());
            p("z", () -> Arrays.deepHashCode(y.getZoneStrings()) + " " + Arrays.toString(y.getZoneStrings()[77]));
            p("h", () -> y.hashCode());
            p("lp", () -> y.getLocalPatternChars());
            p("eq", () -> y.equals(y.clone()) + " " + y.equals(new DateFormatSymbols(l)) + " " + y.equals(new DateFormatSymbols(Locale.UK)));
        }
        p("inst", () -> DateFormat.getInstance().format(d));
        p("def", () -> new SimpleDateFormat().toPattern());
        p("dtdef", () -> DateFormat.getDateTimeInstance().format(d));
        p("bad", () -> DateFormat.getDateInstance(4));
        p("bad2", () -> DateFormat.getTimeInstance(-1));
        p("bad3", () -> DateFormat.getDateTimeInstance(9, 8));
        p("bad4", () -> DateFormat.getDateTimeInstance(0, 8));
        p("n1", () -> new SimpleDateFormat((String) null));
        p("n2", () -> new SimpleDateFormat("y", (Locale) null));
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX");
        p("f", () -> f.format(d));
        p("num", () -> f.format(5L));
        p("dbl", () -> f.format(5.7));
        p("str", () -> f.format("x"));
        p("null", () -> f.format((Object) null));
        p("nd", () -> f.format((Date) null));
        p("pe", () -> f.parse("zz"));
        p("po", () -> f.parseObject("zz"));
        p("pn", () -> f.parse(null));
        p("ci", () -> f.formatToCharacterIterator(null));
        p("ci2", () -> f.formatToCharacterIterator("s"));
        p("lpat", () -> f.toLocalizedPattern());
        p("ap1", () -> {
            f.applyPattern("yy'");
            return 1;
        });
        p("still", () -> f.toPattern());
        p("ap2", () -> {
            f.applyLocalizedPattern("dd.MM.yy 'at' HH");
            return f.toPattern() + f.format(d);
        });
        p("ap3", () -> {
            f.applyLocalizedPattern("bb");
            return 1;
        });
        p("ap4", () -> {
            f.applyLocalizedPattern("yy'");
            return 1;
        });
        p("ap5", () -> {
            f.applyPattern(null);
            return 1;
        });
        p("XXXX", () -> new SimpleDateFormat("XXXX"));
        p("hash", () -> f.hashCode());
        p("eq", () -> f.equals(f.clone()));
        p("eq2", () -> f.equals(new SimpleDateFormat("dd.MM.yy 'at' HH")));
        p("eq3", () -> f.equals(new SimpleDateFormat("dd.MM.yy 'at' HH", Locale.UK)));
        p("nf", () -> ((DecimalFormat) f.getNumberFormat()).toPattern());
        DateFormatSymbols y = new DateFormatSymbols();
        y.setMonths(new String[] {"a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l", ""});
        y.setZoneStrings(new String[][] {{"America/New_York", "Long", "L", "Summer", "S"}});
        y.setAmPmStrings(new String[] {"x", "y"});
        y.setEras(new String[] {"before"});
        y.setLocalPatternChars("ABCDEFGHIJKLMNOPQRSTUVW");
        SimpleDateFormat g = new SimpleDateFormat("G yyyy MMMM dd hh:mm a z zzzz", y);
        p("g", () -> g.format(d));
        p("g2", () -> g.parse(" 2009 b 13 06:31 y L Long"));
        p("g3", () -> g.format(new Date(1244567890123L)));
        p("glp", () -> g.toLocalizedPattern());
        p("yh", () -> y.hashCode());
        p("zs", () -> {
            y.setZoneStrings(new String[][] {{"a"}});
            return 1;
        });
        p("sm", () -> {
            y.setMonths(null);
            return 1;
        });
        p("sl", () -> {
            y.setLocalPatternChars(null);
            return 1;
        });
        p("sz", () -> {
            y.setZoneStrings(null);
            return 1;
        });
        p("century", () -> {
            SimpleDateFormat s = new SimpleDateFormat("MM/dd/yy");
            s.set2DigitYearStart(new Date(0));
            return s.parse("01/11/69").getTime() + " " + s.parse("01/11/71").getTime() + " " + s.parse("1/1/70").getTime() + " " + s.parse("12/31/69").getTime() + " "
                    + s.parse("01/11/0069").getTime() + " " + s.get2DigitYearStart().getTime();
        });
        for (int i = 0; i < 17; i++) {
            int c = i;
            p("cf" + i, () -> DateFormat.Field.ofCalendarField(c) + "");
        }
        p("cf17", () -> DateFormat.Field.ofCalendarField(17));
        p("gcf", () -> DateFormat.Field.HOUR1.getCalendarField() + " " + DateFormat.Field.YEAR.getCalendarField());
        p("al", () -> {
            for (Locale l : new Locale[] {Locale.US, Locale.UK, Locale.ROOT, Locale.ENGLISH}) if (!Arrays.asList(DateFormat.getAvailableLocales()).contains(l)) return l;
            return "all";
        });
        p("nfset", () -> {
            SimpleDateFormat s = new SimpleDateFormat("y-MM-dd H");
            DecimalFormat n = new DecimalFormat("0.0;0.0-");
            s.setNumberFormat(n);
            return s.format(d) + " " + s.parse("2009-01-02 5");
        });
        p("cal", () -> {
            SimpleDateFormat s = new SimpleDateFormat("YYYY-'W'ww-u");
            GregorianCalendar c = new GregorianCalendar(Locale.UK);
            c.setMinimalDaysInFirstWeek(4);
            c.setFirstDayOfWeek(2);
            s.setCalendar(c);
            return s.format(d) + " " + s.parse("2009-W53-7") + " " + s.isLenient() + s.getTimeZone().getID();
        });
    }
}
