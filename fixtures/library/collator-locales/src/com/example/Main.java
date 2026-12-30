package com.example;

import java.text.CollationElementIterator;
import java.text.Collator;
import java.text.RuleBasedCollator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The order of all characters and of many strings in the collator of each locale. */
public class Main {
    /** What locales have as one letter, and what is around it. */
    private static final String[] PARTS = {
        "a", "A", "aa", "AA", "Aa", "c", "C", "ch", "cs", "CS", "ccs", "d", "dz", "dzs", "Dz", "DZS", "ddz", "e", "g", "gy", "ggy", "h", "H", "i", "k", "l", "ll", "lj", "LJ", "ly", "n", "nj", "ny",
        "o", "s", "sz", "ssz", "t", "ty", "u", "x", "z", "zs", "zzs", "\u0301", "\u0308", "\u030c", "\u0302", "\u0323", "\u0309", "\u00e5", "\u00f8", "\u00e6", "\u0111", "\u0131", "\u0130", "\u00df", "\u00f1",
        "\u0e01", "\u0e40", "\u0e2e", "\u0e48", "\u0e33", "\u0ec0", "\u0e81", "\u0915", "\u094d", "\u0937", "\u093c", "\u0902", "\u05d0", "\u05b7", "\u05dc", "\u0627", "\u0653", "\u0654", "\u0644", "\u064b",
        "\u30ab", "\u30fc", "\u3099", "\u309b", "\u304b", "\u30a2", "\u30cf", "\u309c", "\u30fd", "\u309d", "\uac00", "\u1100", "\u1161", "\u4e00", "\u9fa5", "\u0439", "\u0438", "\u0306", "\u0451", "-", " ", "1", "@"
    };

    private static int orders(RuleBasedCollator collator, String text) {
        CollationElementIterator all = collator.getCollationElementIterator(text);
        int hash = 7;
        for (int order; (order = all.next()) != CollationElementIterator.NULLORDER; ) hash = 31 * hash + order;
        return hash;
    }

    public static void main(String[] args) {
        Map<Collator, List<String>> names = new LinkedHashMap<>();
        Locale[] available = Collator.getAvailableLocales();
        String[] all = new String[available.length];
        for (int i = 0; i < all.length; i++) all[i] = available[i].toString();
        Arrays.sort(all);
        System.out.println(all.length + " " + String.join(" ", all));
        Locale[] locales = Locale.getAvailableLocales();
        Arrays.sort(locales, (a, b) -> a.toString().compareTo(b.toString()));
        for (Locale locale : locales) names.computeIfAbsent(Collator.getInstance(locale), key -> new ArrayList<>()).add(locale.toString());
        int number = 0;
        for (Map.Entry<Collator, List<String>> each : names.entrySet()) {
            RuleBasedCollator collator = (RuleBasedCollator) each.getKey();
            System.out.println(each.getValue());
            StringBuilder line = new StringBuilder().append(collator.hashCode()).append(' ').append(collator.getStrength()).append(collator.getDecomposition());
            int hash = 0;
            // Only some of the many ideographs and syllables, each time others.
            for (int c = 0; c < 0x30000; c += c < 0x3400 || c >= 0xF900 && c < 0x10000 ? 1 : 48) {
                hash = 31 * hash + orders(collator, Character.toString(c < 0x3400 ? c : c + number % 48));
                if ((c & 0xFFF) < 48) line.append(' ').append(Integer.toHexString(hash));
            }
            number++;
            System.out.println(line);
            line.setLength(0);
            for (int mode = 0; mode < 3; mode++) {
                collator.setDecomposition(mode);
                hash = 0;
                for (int i = 0; i < PARTS.length; i++) {
                    // All pairs for the orders, some of them for what is made of the orders.
                    boolean chosen = i % 6 == number % 6;
                    if (mode != 0 && !chosen) continue;
                    String a = PARTS[i];
                    for (String b : PARTS) {
                        hash = 31 * hash + orders(collator, a + b);
                        if (mode == 0 && !b.equals("z")) hash = 31 * hash + orders(collator, a + b + (i % 2 == 0 ? "\u30fc" : "z"));
                        if (!chosen) continue;
                        hash = 31 * hash + collator.compare(a, b);
                        hash = 31 * hash + collator.getCollationKey(b + a + "q").hashCode();
                    }
                }
                line.append(Integer.toHexString(hash)).append(' ');
            }
            System.out.println(line);
        }
    }
}
