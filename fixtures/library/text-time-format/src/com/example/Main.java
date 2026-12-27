package com.example;

import java.text.FieldPosition;
import java.text.Format;
import java.text.MessageFormat;
import java.text.ParseException;
import java.text.ParsePosition;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DecimalStyle;
import java.util.Locale;

/** Formatters of java.time as a java.text.Format. */
public class Main {
    static void p(String n, java.util.concurrent.Callable<Object> c) {
        try {
            System.out.println(n + ": " + c.call());
        } catch (Throwable e) {
            System.out.println(n + ": " + e + (e.getCause() != null ? " / " + e.getCause() : "") + (e instanceof ParseException ? ((ParseException) e).getErrorOffset() : ""));
        }
    }

    public static void main(String[] args) {
        Format f = DateTimeFormatter.ISO_DATE.toFormat(), g = DateTimeFormatter.ofPattern("d MMM uuuu").toFormat(LocalDate::from);
        LocalDate d = LocalDate.of(2024, 2, 29);
        p("a", () -> f.format(d));
        p("b", () -> f.format("x"));
        p("c", () -> f.format(null));
        p("d", () -> f.format(LocalTime.NOON));
        p("e", () -> g.format(d));
        p("f", () -> f.parseObject("2024-02-29"));
        p("g", () -> g.parseObject("29 Feb 2024"));
        p("h", () -> g.parseObject("30 Feb 2023"));
        p("i", () -> g.parseObject("x"));
        p("j", () -> g.parseObject("29 Feb 2024z"));
        p("k", () -> g.parseObject(null));
        for (String s : new String[] {"29 Feb 2024z", "x", "31 Feb 2023", "30 Fex", "99 Feb 2023", "29 Feb 2024"}) for (int i = 0; i < 16; i += 15) {
            int k = i;
            p(s + k, () -> {
                ParsePosition q = new ParsePosition(k);
                Object o = g.parseObject(s, q);
                return o + " " + q;
            });
        }
        p("l", () -> DateTimeFormatter.ISO_DATE.toFormat(null));
        p("m", () -> g.format(d, new StringBuffer("ab"), new FieldPosition(3)));
        p("n", () -> f.format(d, null, null));
        p("o", () -> new MessageFormat("{0} {1}").format(new Object[] {d, f}) != null);
        p("q", () -> {
            MessageFormat m = new MessageFormat("on {0}!");
            m.setFormat(0, g);
            return m.format(new Object[] {d}) + m.toPattern() + m.parse("on 1 Mar 2020!")[0];
        });
        p("r", () -> f.formatToCharacterIterator(d).getAttributes());
        p("s", () -> DecimalStyle.getAvailableLocales().contains(Locale.US));
    }
}
