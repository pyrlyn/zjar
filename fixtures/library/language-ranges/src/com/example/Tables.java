package com.example;

import java.util.*;
import java.util.function.*;

/** Lists in no order, and every language and region with its equals. */
final class Tables {
    static void p(String n, Supplier<Object> s) {
        Object o;
        try {
            o = s.get();
            if (o instanceof List) o = ((List<?>) o).toString();
        } catch (Throwable e) {
            o = e;
        }
        System.out.println(n + " -> " + o);
    }

    static List<Locale.LanguageRange> hand(Object... a) {
        List<Locale.LanguageRange> l = new ArrayList<>();
        for (int i = 0; i < a.length; i += 2) l.add(new Locale.LanguageRange((String) a[i], (Double) a[i + 1]));
        return l;
    }

    static void main(String[] a) {
        List<String> t = List.of("de", "fr-FR", "en", "en-US", "de-DE", "en-GB");
        Object[][] hs = {
            {
                "en", 1.0, "en-us", 0.0
            }, {"en-us", 0.0, "en", 1.0}, {"de", .5, "en", 1.0, "de-de", 0.0}, {"de", .5, "*", 1.0, "de-de", 0.0}, {"*", 0.0, "en", 1.0}, {"en", 1.0, "*", 0.0},
                {"en-*", 1.0, "*", 0.0}, {"en-*", 1.0, "*", 0.3}, {"fr", 1.0, "*", 0.3, "en-*", 0.0}, {"fr", 1.0, "*", 0.3}, {"en", 0.0}, {"*", 0.3, "*", 0.2},
                {"en", -0.0, "de", 1.0}, {"en", Double.NaN}, {"en", 1.0, "en", 0.0}, {"en-us-x-a", 0.0, "en-us", 1.0}, {"en-gb", 1.0, "fr-*", 1.0,
                "*-de", 1.0}, {"en-gb", 1.0, "*-de", 0.0, "de", 1.0}, {"*-*", 0.0, "de", 1.0}
        };
        for (Object[] h : hs) {
            List<Locale.LanguageRange> l = hand(h);
            String n = Arrays.toString(h);
            p("lt " + n, () -> Locale.lookupTag(l, t));
            for (Locale.FilteringMode m : Locale.FilteringMode.values()) p(m + " " + n, () -> Locale.filterTags(l, t, m));
            p("null " + n, () -> Locale.filterTags(l, t, null));
        }
        p("n1", () -> Locale.filterTags(hand("*", 1.0), Arrays.asList((String) null)));
        p("n2", () -> Locale.filterTags(hand("*", 1.0), Arrays.asList(null, "a")));
        p("n3", () -> Locale.filterTags(hand("*", 1.0, "a", 0.0), Arrays.asList(null, "a")));
        for (String s : new String[] {"en-dd-dd", "en-a-b-dd", "en-dda-dd", "en-ddx-dd-x-dd", "en-tp-dd", "en-dd-tp", "en-fr-de", "en-fr-dd", "*-*-dd",
                "en,en;q=5", "en,en;q=x", "cmn-hans", "zh-cmn-hans-cn", "cmn-hans-cn", "cmn-hant-dd", "sgn-dd", "sgn-de-x", "sgn-fr", "sgn-de-latn-dd", "d-dd",
                "x-a-dd", "i-dd", "i-hak-dd", "*-dd-*", "en--dd", "abcdefghi-dd", "no-bok-dd", "ro-md", "zh-min-nan-x-dd", "zh-min-nan-a-dd",
                "ja-latn-hepburn-heploc", "ja-latn-alalc97", "en-heploc-dd"}) p("parse " + s, () -> Locale.LanguageRange.parse(s));
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (char x = 'a'; x <= 'z'; x++) for (char y = 'a'; y <= 'z'; y++) {
            String two = "" + x + y;
            sb.append(Locale.LanguageRange.parse(two)).append(Locale.LanguageRange.parse("en-" + two)).append(Locale.LanguageRange.parse("sgn-" + two));
            for (char z = 'a'; z <= 'z'; z++) {
                List<Locale.LanguageRange> l = Locale.LanguageRange.parse(two + z), k = Locale.LanguageRange.parse("zh-" + two + z + "-dd"),
                        q = Locale.LanguageRange.parse("sgn-" + two + z + "-hans");
                if (l.size() > 1) {
                    sb.append(l);
                    n++;
                }
                sb.append(k).append(q);
            }
        }
        p("all", () -> sb.length() + " " + sb.toString().hashCode());
        System.out.println(n);
        Locale.LanguageRange r = new Locale.LanguageRange("en", Double.NaN);
        System.out.println(r.equals(r) + " " + r.equals(new Locale.LanguageRange("en", Double.NaN)) + " " + r.equals(null) + r.equals("en") + " " + r.hashCode()
                + Locale.FilteringMode.valueOf("MAP_EXTENDED_RANGES").ordinal());
        p("v", () -> Locale.FilteringMode.valueOf("X"));
        p("sz", () -> Locale.LanguageRange.parse("en").getClass().getName() + Locale.LanguageRange.class.getModifiers());
    }
}
