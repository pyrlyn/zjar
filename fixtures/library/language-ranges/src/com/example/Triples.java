package com.example;

import java.util.*;

/** Every list of three ranges out of eight, each with three weights. */
final class Triples {
    static void main(String[] a) {
        List<String> t = List.of("de", "fr-FR", "en", "en-US", "de-DE", "en-GB", "fr", "EN", "De-dE");
        String[] r = {
            "*", "en", "de", "en-us", "fr-*", "*-de", "de-de", "en-gb-x"
        };
        double[] w = {
            1.0, 0.0, 0.5
        };
        long h = 0;
        int n = 0;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 24; i++) for (int j = 0; j < 24; j++) for (int k = 0; k < 24; k++) {
            List<Locale.LanguageRange> l = List.of(new Locale.LanguageRange(r[i / 3], w[i % 3]), new Locale.LanguageRange(r[j / 3], w[j % 3]),
                    new Locale.LanguageRange(r[k / 3], w[k % 3]));
            for (Locale.FilteringMode m : Locale.FilteringMode.values()) {
                Object o;
                try {
                    o = Locale.filterTags(l, t, m);
                } catch (RuntimeException e) {
                    o = e;
                }
                b.append(l).append(m.ordinal()).append(o).append('\n');
            }
            b.append(l).append(Locale.lookupTag(l, t)).append('\n');
            if (b.length() > 100000) {
                if (a.length > 0) System.out.print(b);
                System.out.println(b.toString().hashCode());
                b.setLength(0);
            }
        }
        System.out.println(b.toString().hashCode());
    }
}
