package com.example;

import java.util.*;
import java.util.function.*;

/** Refused ranges, strange tags and errors. */
final class Edges {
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

    static void lt(String r, String... tags) {
        p("lt " + r + " " + Arrays.toString(tags), () -> Locale.lookupTag(ps(r), List.of(tags)));
    }

    static void ft(String r, String... tags) {
        p("ft " + r + " " + Arrays.toString(tags), () -> Locale.filterTags(ps(r), List.of(tags)));
    }

    static void main(String[] a) {
        lt("de,de-DE;q=0", "de");
        lt("de-DE,de;q=0", "de-DE");
        lt("de-DE,de;q=0", "de");
        lt("de,de-DE;q=0", "de-DE", "de");
        lt("de,de-DE;q=0", "de", "de-DE");
        lt("de,d;q=0", "de");
        lt("de,dea;q=0", "de");
        lt("de,de;q=0.0", "de");
        lt("de-DE,de-DE-x;q=0", "de-DE", "de");
        lt("de-DE-a,de-DE;q=0", "de-DE", "de");
        lt("de,fr;q=0", "de");
        lt("de-AT,de-*;q=0", "de-AT", "de");
        lt("de-AT,*-AT;q=0", "de-AT", "de");
        lt("de-AT,*;q=0", "de-AT", "de");
        lt("de-AT,fr,de-AT-x-a;q=0", "de-AT", "de", "fr");
        lt("de-AT,fr,de-AT-x-a;q=0", "fr", "de");
        lt("de-AT-x-a,fr,de-AT;q=0", "de-AT-x-a", "fr");
        lt("zh-TW,zh-*-TW;q=0", "zh-TW");
        lt("zh-TW,zh-T*;q=0", "zh-TW");
        lt("de-DE-1996,de-*;q=0", "de-DE", "de");
        lt("DE", "De");
        lt("de,de-DE-1996;q=0", "de", "de-DE");
        lt("de,de-DE-1996;q=0", "de-DE", "de");
        lt("en-a-b-c", "en-a-b", "en", "en-a");
        lt("en-a-bb-c", "en-a-bb", "en", "en-a");
        lt("en-ab-b-c", "en-ab", "en-ab-b", "en");
        lt("en-ab-b-c", "en-ab-b", "en");
        lt("en-ab-b-cc", "en-ab-b", "en", "en-ab");
        lt("x-a-b", "x", "x-a");
        lt("x-aa-b", "x", "x-aa");
        lt("*-a-b", "en", "x-a");
        lt("*-ab-b", "en", "x-ab");
        lt("*-ab", "en", "x-ab-c", "");
        lt("en-*-bb", "en--bb", "en-bb", "en-c");
        lt("en-*", "en-", "en-é", "en-a_b", "en-c");
        lt("*-*", "-", "a-");
        lt("*;q=0.5,en-a;q=0.1", "en");
        lt("en", "en", "EN");
        lt("en.US");
        lt("de-DE,fr", "de-DE-1996", "fr");
        lt("de-DE,fr", "de", "fr");
        ft("*-*-*", "de", "de-DE", "de-DE-1996");
        ft("de-*-*", "de", "de-DE");
        ft("*-a", "de-a", "a", "de-b-a", "de-bb-a", "x-a", "a-x-a");
        ft("de-*-a", "de-a", "de-b-a", "de-bb-a", "de-bb-a-c", "de-bb");
        ft("de-de-*", "de-DE", "de-DE-a", "de-aa-DE-a", "de-aa-DE");
        ft("*-x-a", "de-x-a", "de-b-x-a");
        ft("de-*-cc-dd", "de-cc-ee-dd", "de-cc-e-dd", "de-cc-dd", "de-cc");
        ft("de-a", "de-abc", "de-a", "de-a-b");
        ft("de,*-a;q=0", "de", "de-aa-a", "de-b");
        ft("*-", "a");
        ft("de-*,*;q=0.1", "a", "de", "de-a");
        ft("*,de-*;q=0", "a", "de", "de-a", "a");
        ft("de,en-*;q=0", "de-a", "de");
        ft("e-*", "e-", "e", "e--a", "E-A");
        ft("*-*", "", "-", "a-", "-a", "a--b");
        ft("*-b", "a--b", "-b");
        ft("en", "en_US", "en-us-", "enx");
        for (Locale l : new Locale[] {new Locale("en", "US"), new Locale("iw"), new Locale("no", "NO", "NY"), new Locale("ja", "JP", "JP"), new Locale("en", "US",
                "a b"), new Locale("EN", "us")}) {
            List<Locale> in = List.of(l);
            p("same " + l, () -> {
                List<Locale> o = Locale.filter(ps("*"), in);
                Locale k = Locale.lookup(ps("en,he,nn,ja"), in);
                return o + " " + (o.get(0) == l) + " " + (k == l) + " " + k;
            });
        }
        List<Locale> two = List.of(new Locale("iw"), new Locale("he"), new Locale("no", "NO", "NY"), Locale.forLanguageTag("nn-NO"), new Locale("en", "US", "a b"),
                Locale.US);
        p("two", () -> {
            List<Locale> o = Locale.filter(ps("*"), two);
            return o;
        });
        p("two", () -> {
            List<Locale> o = Locale.filter(ps("he,en"), two);
            return o;
        });
        for (String s : new String[] {"da;q=0.5,iw;q=0.5,en;q=0.5", "iw;q=0.5,da;q=0.5", "he,iw;q=0.5", "iw;q=0.5,he", "he;q=0.1,en,iw;q=0.5", "de-dd-x-dd",
                "en-bu-dd", "x-dd", "dd", "dd-dd", "iw-dd", "de-dd-1996", "nan-dd", "zh-min-nan-tw", "fr-zr-heploc", "ja-heploc", "ja-hepburn-heploc",
                "sgn-be-fr-x", "sgn-be", "en-fr", "fr-fr", "en-fx", "de-de", "my-mm", "en-gb-oed-x", "en-gb-oxendict", "en-oed", "sl-nedis", "bu",
                "zh-cmn-hans-cn", "cmn-cn", "iw-*", "*-dd", "*-iw", "sh-rs", "de-de-dd", "en-dda", "en-yd-tp", "en-tp", "en-ye", "en-tl", "en-cs",
                "no-nyn", "no-nyn-no", "zh-min", "i-default", "no", "nn", "aaaaaaaa-dd", "en-dd;q=0.3,en-de;q=0.9", "en-de,en-dd",
                "fr-zr,fr", "Accept-Language:", "accept-language: ,en", "accept-language:en;q=2", "e n;q=0 . 5", "en\t",
                "en;q=0.5;", ";q=0.5", ";", "en;q=2;q=1", "e1;q=5", "e1;q=abc", "en;q=-0.0", "en;q=+1", "en;q=1d", "en,en",
                "en-US,en-us;q=0.1", "x", "en-a-dd", "en-x-dd", "en-u-dd", "en,de;q=x", "en;q=0.5,,"}) p("parse "
                                                                        + s, () -> ps(s));
        for (Object[] o : new Object[][] {{"", 2.0}, {"--", 1.0}, {"a--", 1.0}, {"--a", 1.0}, {null, 3.0}, {"-a", 1.0}, {"en", Double.POSITIVE_INFINITY}, {"en",
                -0.0}, {"İ", 1.0}, {"en", 0.1f + 0.0}, {"K", 1.0}, {"*", 0.3}}) p("new " + Arrays.toString(o), () -> {
            Locale.LanguageRange r = new Locale.LanguageRange((String) o[0], (Double) o[1]);
            return r + " " + r.hashCode() + r.equals(new Locale.LanguageRange((String) o[0], 0.0));
        });
        p("m1", () -> Locale.LanguageRange.mapEquivalents(ps("en-us-posix,en-us,en,*"), Map.of("en-us", List.of("a", "*"), "*", List.of("x", "y"))));
        p("m2", () -> Locale.LanguageRange.mapEquivalents(ps("en"), Map.of("en", List.of("e_n"))));
        p("m3", () -> Locale.LanguageRange.mapEquivalents(ps("en,en-gb"), Map.of("en", List.of("en", "de", "en"))));
        p("m4", () -> {
            Map<String, List<String>> m = new HashMap<>();
            m.put("en", null);
            return Locale.LanguageRange.mapEquivalents(ps("en"), m);
        });
        p("m5", () -> {
            Map<String, List<String>> m = new HashMap<>();
            m.put(null, null);
            return Locale.LanguageRange.mapEquivalents(ps("en"), m);
        });
        p("m6", () -> Locale.LanguageRange.mapEquivalents(ps("en-a-b"), Map.of("en", List.of("de"), "en-a", List.of("fr"))));
        p("m7", () -> Locale.LanguageRange.mapEquivalents(ps("en-a-b"), Map.of("en-", List.of("de"))));
        p("m8", () -> Locale.LanguageRange.mapEquivalents(ps("en-en-a"), Map.of("en", List.of("de"))));
        p("m9", () -> Locale.LanguageRange.mapEquivalents(List.of(), null));
        p("m10", () -> Locale.LanguageRange.mapEquivalents(null, null));
        p("m11", () -> Locale.LanguageRange.parse("iw,en", Map.of("he", List.of("ar"))));
        p("m12", () -> Locale.LanguageRange.parse("en;q=0.1,de", Map.of("en", List.of("fr", "de"))));
        p("x1", () -> {
            List<String> l = Locale.filterTags(List.of(), List.of("a"));
            l.add("q");
            return l;
        });
        p("x2", () -> {
            List<String> l = Locale.filterTags(ps("en"), List.of());
            l.add("q");
            return l;
        });
        p("x3", () -> {
            List<Locale> l = Locale.filter(ps("en"), List.of(Locale.FRANCE));
            l.add(Locale.US);
            return l;
        });
        p("x4", () -> {
            List<Locale> l = Locale.filter(ps("en"), List.of());
            l.add(Locale.US);
            return l;
        });
        p("x5", () -> {
            List<Locale.LanguageRange> l = ps(",");
            l.add(ps("a").get(0));
            return l;
        });
        p("x6", () -> {
            List<Locale.LanguageRange> in = ps("en"), l = Locale.LanguageRange.mapEquivalents(in, Map.of());
            return (l == in) + "" + l;
        });
        p("x7", () -> {
            List<String> l = Locale.filterTags(ps("*"), List.of("a"));
            l.add("q");
            return l;
        });
        p("y1", () -> Locale.filterTags(ps("*"), Arrays.asList("a", null)));
        p("y2", () -> Locale.filterTags(ps("en-*"), Arrays.asList("a", null)));
        p("y3", () -> Locale.lookupTag(ps("en"), Arrays.asList("a", null)));
        p("y4", () -> Locale.lookup(ps("en"), Arrays.asList(Locale.FRANCE, null)));
        p("y5", () -> Locale.lookup(Arrays.asList((Locale.LanguageRange) null), List.of(Locale.US)));
        p("y6", () -> Locale.filterTags(ps("*;q=0"), Arrays.asList("a", null)));
        p("y7", () -> Locale.filterTags(ps("en;q=0,*"), Arrays.asList("a", null)));
    }
}
