package com.example;

import java.util.*;
import java.util.function.*;

/** What ranges parse to, and what each mode takes. */
final class Ranges {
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

    static List<Locale.LanguageRange> ps(String s) {
        return Locale.LanguageRange.parse(s);
    }

    static void main(String[] a) {
        for (String s : new String[] {"en", "EN-us;q=0.5,fr;q=0.9, de", "Accept-Language: da, en-gb;q=0.8, en;q=0.7", "accept-language:da", "ACCEPT-LANGUAGE: x",
                "*", "*;q=0.1,en", "en;q=0", "en;q=1", "en;q=1.0", "en;q=1.1", "en;q=-1", "en;q=abc", "en;q=", "en;", "en;p=0.5", "en;q=0.5;q=0.6", "", " ", ",",
                "en,,de", "en,", ",en", "en_US", "e1", "1", "toolonglanguage", "en-toolongsubtag", "en-*", "*-CH", "*-*", "zh-hant-TW", "de-*-DE", "a b",
                "en , de ;q=0.3", "en; q=0.3", "en ;q=0.3", "en;Q=0.3", "iw", "he", "iw-IL", "ji", "in;q=0.4", "no-bok", "nb", "zh-min-nan",
                "zh-guoyu", "cmn", "sgn-be-fr", "i-klingon", "i-lux", "art-lojban", "en-GB-oed", "sr-Cyrl-RS,sr;q=0.5",
                "zh-TW,zh;q=0.5,en;q=0.5,ja;q=0.5", "en,en;q=0.2", "en;q=0.2,en", "ar-yu", "de-dd", "my-bu", "fr-zr",
                "ja-jp-hepburn-heploc", "x-foo", "en-x-a", "mo", "sh", "en-US-u-ca-buddhist", "q=0.3", "en;q=0.33333333",
                "en;q=1e-1", "en;q=.5", "en;q=0x1p-1", "en;q=NaN", "en;q=0.5f", "de;q=0.5,en;q=0.5,fr;q=0.50",
                "-en", "en-", "en--us", "*en", "e*", "scc-RS;q=0.9", "scr", "ro-md", "qqq-QQ", "und",
                "en\u00e9"}) p("parse " + s, () -> ps(s));
        p("null", () -> ps(null));
        p("map", () -> Locale.LanguageRange.parse("zh-TW,en;q=0.5", Map.of("zh", List.of("zh", "zh-Hans"), "zh-tw", List.of("zh-TW", "zh-Hant"))));
        p("map2", () -> Locale.LanguageRange.parse("zh-TW,en;q=0.5", Map.of("zh", List.of("zh", "zh-Hans"))));
        p("map3", () -> Locale.LanguageRange.parse("zh-TW", Map.of()));
        p("map4", () -> Locale.LanguageRange.parse("zh-TW", null));
        p("equ", () -> Locale.LanguageRange.mapEquivalents(ps("zh-TW,en;q=0.5,*;q=0.1"), Map.of("zh", List.of("zh", "ZH-Hans"), "en", List.of("en", "fr"))));
        p("equ2", () -> Locale.LanguageRange.mapEquivalents(ps("en"), Map.of()));
        p("equ3", () -> Locale.LanguageRange.mapEquivalents(ps("en"), null));
        p("equ4", () -> Locale.LanguageRange.mapEquivalents(null, Map.of("a", List.of("b"))));
        p("equ5", () -> Locale.LanguageRange.mapEquivalents(ps("en"), Map.of("en", List.of())));
        p("equ6", () -> Locale.LanguageRange.mapEquivalents(List.of(), Map.of("en", List.of("a"))));
        p("equ7", () -> Locale.LanguageRange.mapEquivalents(ps("en-us-posix;q=0.3"), Map.of("EN-us", List.of("fr-ca", "x"))));
        for (Object[] o : new Object[][] {{"en", 1.0}, {"EN-us", 0.5}, {"*", 0.0}, {"", 1.0}, {"en", 1.5}, {"en", -0.1}, {"en", Double.NaN}, {null, 1.0}, {"e n",
                1.0}, {"en_US", 1.0}, {"en-", 1.0}, {"-", 1.0}, {"*-us", 1.0}, {"iw", 1.0}, {"en-12345678", 1.0}, {"en-123456789", 1.0}, {"e*-us", 1.0}, {"e1",
                        1.0}, {"en-**", 1.0}, {" en ", 1.0}, {"en-u1-a", 1.0}, {"12", 1.0}}) p("new " + Arrays.toString(o), () -> {
            Locale.LanguageRange r = new Locale.LanguageRange((String) o[0], (Double) o[1]);
            return r + " " + r.getRange() + " " + r.getWeight() + " " + r.hashCode() + " " + r.equals(new Locale.LanguageRange((String) o[0]));
        });
        p("one", () -> new Locale.LanguageRange("Fr").toString() + Locale.LanguageRange.MAX_WEIGHT + Locale.LanguageRange.MIN_WEIGHT
                + new Locale.LanguageRange("fr").equals("fr"));
        List<String> tags = List.of("de", "de-DE", "de-Latn-DE", "de-DE-1996", "de-Deva-DE", "de-AT", "de-DE-x-goethe", "en", "en-US", "EN-gb", "fr-CA", "fr",
                "ja-JP", "zh-Hant-TW", "zh-TW", "sr-Cyrl-RS", "x-foo", "de-x-DE", "en-US", "bad_tag", "", "de-Latn-DE-1996");
        List<Locale> ls = new ArrayList<>();
        for (String t : tags) ls.add(Locale.forLanguageTag(t));
        ls.add(new Locale("en", "US", "WIN"));
        ls.add(Locale.ROOT);
        ls.add(new Locale("iw"));
        for (String s : new String[] {"de-DE", "de-*-DE", "*-DE", "*", "*,de", "de;q=0.1,en", "en;q=0", "de-DE;q=0,de", "de;q=0.5,de-DE;q=0", "*;q=0", "*;q=0,en",
                "en,*;q=0", "fr-*", "de-*", "zh-Hant", "zh", "x-foo", "it", "de-Latn", "*-*", "en-US,en;q=0.5,*;q=0.1", "de-de-1996", "*-TW", "sr-*-RS,ja", "he",
                "fr;q=0.9,en;q=0.9", "zh-*-TW;q=0,zh", "en-gb", "de-DE-*-goethe", "de-*-goethe", "de-DE-x"}) {
            p("tags " + s, () -> Locale.filterTags(ps(s), tags));
            p("loc " + s, () -> Locale.filter(ps(s), ls));
            p("lt " + s, () -> Locale.lookupTag(ps(s), tags));
            p("lk " + s, () -> Locale.lookup(ps(s), ls));
            for (Locale.FilteringMode m : Locale.FilteringMode.values()) {
                p(m + " " + s, () -> Locale.filterTags(ps(s), tags, m));
                p(m + " loc " + s, () -> Locale.filter(ps(s), ls, m));
            }
        }
        p("e1", () -> Locale.filterTags(List.of(), tags));
        p("e2", () -> Locale.filterTags(ps("en"), List.of()));
        p("e3", () -> Locale.filterTags(null, tags));
        p("e4", () -> Locale.filterTags(ps("en"), null));
        p("e5", () -> Locale.filter(ps("en"), null));
        p("e6", () -> Locale.filter(null, ls));
        p("e7", () -> Locale.lookup(List.of(), ls));
        p("e8", () -> Locale.lookup(null, ls));
        p("e9", () -> Locale.lookupTag(ps("en"), null));
        p("e10", () -> Locale.lookup(ps("en"), List.of()));
        p("e11", () -> Locale.filterTags(ps("en"), tags, null));
        p("e12", () -> Locale.filterTags(ps("en-*"), tags, null));
        p("e13", () -> Locale.filterTags(Arrays.asList((Locale.LanguageRange) null), tags));
        p("e14", () -> Locale.filterTags(ps("en"), Arrays.asList("en", null)));
        p("e15", () -> Locale.filter(ps("en"), Arrays.asList(Locale.US, null)));
        p("ro", () -> {
            List<Locale.LanguageRange> l = ps("en,de");
            l.add(new Locale.LanguageRange("x"));
            return l;
        });
        p("ro2", () -> {
            List<String> l = Locale.filterTags(ps("en,de"), tags);
            l.add("x");
            return l;
        });
        p("ro3", () -> {
            List<Locale.LanguageRange> l = Locale.LanguageRange.mapEquivalents(ps("en"), null);
            l.add(new Locale.LanguageRange("x"));
            return l;
        });
        p("dup", () -> Locale.filterTags(ps("en"), List.of("en", "EN", "en", "En-us", "en-US")));
        p("dup2", () -> Locale.filterTags(ps("*"), List.of("en", "EN", "en", "En-us", "en-US")));
        p("order", () -> Locale.filterTags(List.of(new Locale.LanguageRange("en", 0.1), new Locale.LanguageRange("de", 0.9)), tags));
        p("ork", () -> Locale.lookupTag(List.of(new Locale.LanguageRange("en", 0.1), new Locale.LanguageRange("de", 0.9)), tags));
        p("modes", () -> Arrays.toString(Locale.FilteringMode.values()));
    }
}
