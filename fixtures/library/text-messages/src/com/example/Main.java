package com.example;

import java.text.AttributedCharacterIterator;
import java.text.ChoiceFormat;
import java.text.DateFormat;
import java.text.DecimalFormat;
import java.text.FieldPosition;
import java.text.Format;
import java.text.MessageFormat;
import java.text.NumberFormat;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TimeZone;
import java.util.TreeMap;

/** Message and choice formats, and random patterns for them. */
public class Main {
    static void p(String n, java.util.concurrent.Callable<Object> c) {
        try {
            Object o = c.call();
            System.out.println(n + ": " + (o instanceof Object[] ? Arrays.deepToString((Object[]) o) : o));
        } catch (Throwable e) {
            System.out.println(n + ": " + e + (e.getCause() != null ? " / " + e.getCause() : ""));
        }
    }

    static String at(MessageFormat f, Object[] a) {
        StringBuilder q = new StringBuilder();
        AttributedCharacterIterator it = f.formatToCharacterIterator(a);
        for (char c = it.first(); c != AttributedCharacterIterator.DONE; c = it.next()) q.append(c).append(new TreeMap<>(str(it.getAttributes())));
        return q.toString();
    }

    static Map<String, String> str(Map<AttributedCharacterIterator.Attribute, Object> m) {
        Map<String, String> r = new HashMap<>();
        m.forEach((k, v) -> r.put(k + "", v + ""));
        return r;
    }

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
        Date d = new Date(1234567890123L);
        Object[] v = {7, d, "text", -1234.5, null, 1L};
        String[] P = {"{0}", "a {0} b {2} {3}", "{1}", "{1,date}", "{1,time}", "{1,date,short}", "{1,date,medium}", "{1,date,long}", "{1,date,full}",
                "{1,time,short} {1,time,full}", "{1,date,yyyy-MM-dd'T'HH}", "{3,number}", "{3,number,integer}", "{3,number,currency}", "{3,number,percent}",
                "{3,number,#,##0.000}", "{0,choice,0#none|1#one|1<many {0}}", "{0,choice,0#none|1#one|1<many '{0}'}", "{4}", "{9}", "'{0}' {0}", "''{0}''", "it's {0}", "{0",
                "}", "{", "{a}", "{-1}", "{0,foo}", "{ 0 }", "{0 , number }", "{0,number,#.##;(#)}", "{1,DATE}", "{1, Date , SHORT}", "{0,number,x{y}z}", "a{0}{2}{0}",
                "{0,choice,1.0#a{1,date,yy}|2#b}", "{0,}", "{0,number,}", "", "{}", "{0}}", "'{'{0}'}'", "'", "'a", "{0,number,'#'#}", "{12}", "{0,date,q}", "{0,number,0.0.0}",
                "{0,choice,x}", "{99999999999}", "{2,number}", "{2,date}", "{0,date}", "{0,choice,0#z|7#{2}|8#h}", "{1,date,EEE, MMM d, ''yy}",
                "{0,choice,0#'''q'''|1#it''s {0}}", "{5} {0} {5}", "{0x}", "{0,number,#,#}", "{00}", "{+1}", "{\u0661}", "a'{'b", "{0,choice}", "{1,time,HH:mm '{'z'}'}"};
        for (String s : P) {
            p("P " + s, () -> {
                MessageFormat f = new MessageFormat(s);
                return f.toPattern() + " | " + f.format(v) + " | " + Arrays.toString(f.getFormats()).replaceAll("@[0-9a-f]+", "") + " " + f.getFormatsByArgumentIndex().length
                        + " " + f.equals(new MessageFormat(f.toPattern())) + " " + f.hashCode();
            });
            p("A", () -> at(new MessageFormat(s), v));
            p("R", () -> {
                MessageFormat f = new MessageFormat(s);
                return f.parse(f.format(v));
            });
            p("0", () -> new MessageFormat(s).format(new Object[0]));
            p("N", () -> new MessageFormat(s, Locale.UK).format((Object) null));
            p("PP", () -> {
                MessageFormat f = new MessageFormat(s);
                ParsePosition q = new ParsePosition(1);
                Object[] r = f.parse("x7 text", q);
                return Arrays.toString(r) + q;
            });
        }
        p("static", () -> MessageFormat.format("{0} {1}", 1, "x"));
        p("static2", () -> MessageFormat.format("{0,number,#}{0}", 10000));
        p("static3", () -> MessageFormat.format((String) null, 1));
        p("static4", () -> MessageFormat.format("{0}", (Object[]) null));
        p("null", () -> new MessageFormat(null));
        p("nl", () -> new MessageFormat("{0}", null).format(new Object[] {"s"}));
        MessageFormat f = new MessageFormat("a{1}b{0}c{1}");
        p("sf", () -> {
            f.setFormat(0, new ChoiceFormat("0#x|1#y"));
            return f.toPattern() + f.format(new Object[] {1, 2});
        });
        p("sfa", () -> {
            f.setFormatByArgumentIndex(1, NumberFormat.getPercentInstance());
            return f.toPattern() + f.format(new Object[] {1, 2});
        });
        p("sfs", () -> {
            f.setFormats(new Format[] {null, new SimpleDateFormat("yy")});
            return f.toPattern();
        });
        p("sfas", () -> {
            f.setFormatsByArgumentIndex(new Format[] {NumberFormat.getCurrencyInstance(), DateFormat.getDateInstance(DateFormat.LONG), null});
            return f.toPattern();
        });
        p("sfb", () -> {
            f.setFormat(3, null);
            return 1;
        });
        p("sfai", () -> {
            f.setFormatByArgumentIndex(9, null);
            return 1;
        });
        p("loc", () -> f.getLocale());
        p("setloc", () -> {
            f.setLocale(Locale.UK);
            f.applyPattern("{0,number,currency} {1,date}");
            return f.format(new Object[] {5, d}) + f.getLocale() + f.toPattern();
        });
        p("fmts", () -> {
            MessageFormat g = new MessageFormat("{0}{1}{2}{3}{4}{5}{6}");
            g.setFormats(new Format[] {DateFormat.getTimeInstance(DateFormat.DEFAULT), DateFormat.getTimeInstance(DateFormat.SHORT),
                    DateFormat.getDateInstance(DateFormat.FULL), NumberFormat.getIntegerInstance(), NumberFormat.getInstance(), new DecimalFormat("'{'0'}'"),
                    new MessageFormat("{0}")});
            return g.toPattern();
        });
        p("parse", () -> new MessageFormat("{0} is {1}").parse("a is b is c"));
        p("parse2", () -> new MessageFormat("{0,number}/{1}").parse("12/x y"));
        p("parsef", () -> new MessageFormat("{0,number}/{1}").parse("q"));
        p("parsen", () -> new MessageFormat("{0}").parse(null));
        p("parsenp", () -> new MessageFormat("{0}").parse(null, new ParsePosition(0)));
        p("po", () -> new MessageFormat("x{0}").parseObject("y"));
        p("rep", () -> new MessageFormat("{0}{0}").parse("ab"));
        p("same", () -> new MessageFormat("{0}-{0}").parse("a-b"));
        p("pos", () -> {
            FieldPosition q = new FieldPosition(MessageFormat.Field.ARGUMENT);
            String s = new MessageFormat("a{0}b{1}").format(new Object[] {12, "xy"}, new StringBuffer("zz"), q).toString();
            return s + q;
        });
        p("pos0", () -> {
            FieldPosition q = new FieldPosition(0);
            String s = new MessageFormat("a{0}b{1}").format(new Object[] {12, "xy"}, new StringBuffer("zz"), q).toString();
            return s + q;
        });
        p("cin", () -> new MessageFormat("{0}").formatToCharacterIterator(null));
        p("notarr", () -> new MessageFormat("{0}").format("s"));
        p("clone", () -> {
            MessageFormat g = (MessageFormat) f.clone();
            g.applyPattern("q{0}");
            return f.toPattern() + g.toPattern() + f.equals(g) + f.equals(f.clone());
        });
        Random r = new Random(5);
        String C = "{}'0123,, number choice date#|<a. ";
        for (int i = 0; i < 1500; i++) {
            StringBuilder b = new StringBuilder();
            int n = r.nextInt(14);
            for (int k = 0; k < n; k++) {
                int u = r.nextInt(12);
                b.append(u == 0 ? "{0}" : u == 1 ? "{1,number}" : u == 2 ? "{0,choice,0#a|1#b}" : u == 3 ? "''" : u == 4 ? "{2,date,yy}" : "" + C.charAt(r.nextInt(C.length())));
            }
            String s = b.toString();
            Object[] w = {3, 4.5, d, "s"};
            p("F " + s, () -> {
                MessageFormat g = new MessageFormat(s);
                return g.toPattern() + " | " + g.format(w) + " | " + g.hashCode() + " " + g.getFormats().length + " " + g.getFormatsByArgumentIndex().length;
            });
            p("G", () -> new MessageFormat(s).parse(MessageFormat.format(s, w)));
        }
        String D = "012.5-<#\u2264|a'\u221e E";
        for (int i = 0; i < 1500; i++) {
            StringBuilder b = new StringBuilder();
            int n = r.nextInt(12);
            for (int k = 0; k < n; k++) b.append(r.nextInt(5) == 0 ? i % 10 + k + "#x|" : "" + D.charAt(r.nextInt(D.length())));
            String s = b.toString();
            p("C " + s, () -> {
                ChoiceFormat g = new ChoiceFormat(s);
                return g.toPattern() + " | " + Arrays.toString(g.getLimits()) + Arrays.toString(g.getFormats()) + g.format(3) + " " + g.format(-1e9) + g.format(Double.NaN)
                        + " " + g.hashCode() + " " + g.parse("xa") + g.equals(new ChoiceFormat(g.toPattern()));
            });
        }
    }
}
