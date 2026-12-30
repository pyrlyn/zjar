package com.example;

import java.util.Locale;

/** Strings in upper and in lower case, and compared without regard to case. */
public class Main {
    static int hash = 7;

    static void add(String text) {
        hash = hash * 31 + text.hashCode();
        hash = hash * 31 + text.length();
    }

    static void show(String text) {
        String upper = text.toUpperCase(), lower = text.toLowerCase();
        System.out.println(text + " " + upper + " " + upper.length() + " " + (upper == text) + " " + lower + " " + lower.length() + " " + (lower == text));
    }

    static void compare(String a, String b) {
        System.out.println(a + " " + b + " " + a.equalsIgnoreCase(b) + " " + a.compareToIgnoreCase(b) + " " + b.compareToIgnoreCase(a)
            + " " + a.regionMatches(true, 0, b, 0, b.length()) + " " + a.regionMatches(false, 0, b, 0, b.length()));
    }

    /** All of ASCII, whose letters have other characters next to them. */
    static void ascii() {
        StringBuilder all = new StringBuilder();
        for (char c = 0; c < 128; c++) all.append(c);
        String text = all.toString();
        System.out.println(text.toUpperCase().substring(32) + text.toLowerCase().substring(32));
        add(text.toUpperCase());
        add(text.toLowerCase());
    }

    static void nulls() {
        System.out.println("a".equalsIgnoreCase(null));
        try {
            "a".compareToIgnoreCase(null);
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        for (int i = 0; i < 4; i++) {
            try {
                System.out.println("a".regionMatches(i % 2 == 0, i < 2 ? 0 : -1, null, 0, 0));
            } catch (NullPointerException e) {
                System.out.println(e.getMessage());
            }
        }
        for (int i = 0; i < 2; i++) {
            try {
                System.out.println(i == 0 ? "a".toUpperCase(null) : "a".toLowerCase(null));
            } catch (NullPointerException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    /** Which sigma characters let stand after and before themselves. */
    static void sigmas() {
        String sigma = "\u03a3";
        // All of the first alphabets, and some of each later one.
        for (int c = 0; c <= Character.MAX_CODE_POINT; c += c < 0x600 ? 1 : c < 0x3400 ? 7 : c < 0x20000 ? 151 : 2003) {
            String text = new String(new int[] {c}, 0, 1);
            add((text + sigma + text + "a a1" + text + "1" + sigma).toLowerCase());
            add(("a" + text + sigma + text + "a a" + text + sigma).toLowerCase());
            add(("a" + text + "a" + sigma + text + text + "a").toLowerCase());
        }
        System.out.println("sigmas " + hash);
        // Places among the letters that have no character, and formats that end a word.
        for (int c : new int[] {0x18cd5, 0x18cd6, 0x18cff, 0x18d00, 0x2a6dd, 0x2a6de, 0x2a6ff, 0x2b735, 0x2b73f, 0x2b81e, 0x2b81f, 0x2cea2, 0x2ceaf,
            0x2ceb0, 0x2fa1d, 0x2fa1e, 0x2ffff, 0x30000, 0x3134b, 0x110bd, 0x110cd, 0x13438, 0x1bca3, 0x1d17a, 0xe0001, 0xe0020, 0xe007f, 0xad, 0x2027,
            0x3005, 0x3041, 0x3094, 0x3095, 0x309d, 0x309e, 0x30a1, 0x30fa, 0x30fc, 0x30fe, 0x4e00, 0x9fa5, 0x9fa6, 0xf900, 0xfa2d, 0xfa2e,
            0x2b0, 0x2b8, 0x2b9, 0x2c0, 0x2c1, 0x2e0, 0x2e4, 0x37a, 0x1d2c, 0x1d61, 0x1d62, 0x2160, 0x217f, 0x2180, 0x24b6}) {
            String text = new String(new int[] {c}, 0, 1);
            String lower = ("." + text + "\u0345\u03a3 a" + text + "\u0345\u03a3 a" + text + "\u03a3 a\u03a3" + text + "a -" + text + sigma).toLowerCase();
            System.out.println(c + " " + lower);
            add(lower);
        }
        String[] parts = {"a", "1", "\u0301", "\u0345", "\u200d", "'", ",", "-", " ", "\u0903", "\u0964", "\ud801\udc00", "\ud83a\udd30"};
        for (String a : parts) {
            for (String b : parts) {
                for (String c : parts) {
                    add((a + b + sigma + c).toLowerCase());
                    add(("a" + a + b + sigma + c).toLowerCase());
                    add((a + sigma + b + c).toLowerCase());
                }
            }
        }
        System.out.println("sigmas in words " + hash);
        for (String text : new String[] {"\u039f\u0394\u03a5\u03a3\u03a3\u0395\u03a5\u03a3", "\u03a3", "\u0001\udc00\u03a3", "a\ud801\u03a3\ud801a", "\u03a3.", "\u0391\u03a3.\u03a3", "\u0391\u03a3 \u0391\u03a3", "\u0391'\u03a3'\u0391", "\u0391'\u03a3''\u0391"}) show(text);
    }

    public static void main(String[] args) {
        ascii();
        for (String text : new String[] {"", "abc", "ABC", "aBc 12", "stra\u00dfe", "\u00ff\u00b5", "\u0130\u0131", "\ufb03", "\u0149", "\u01c5\u01f0", "\u1f80\u1fb7",
            "\ud801\udc28\ud801\udc00", "\ud83d\ude00", "\ud801", "\udc28x", "z\u0345"}) show(text);
        for (int c = 0; c <= Character.MAX_VALUE; c++) {
            String text = String.valueOf((char) c);
            String upper = text.toUpperCase(), lower = text.toLowerCase();
            add(upper);
            add(lower);
            hash = hash * 31 + (upper == text ? 1 : 2) + (lower == text ? 4 : 8);
        }
        System.out.println("units " + hash);
        for (int block = 0x10000; block < Character.MAX_CODE_POINT; block += 0x400) {
            int[] characters = new int[0x400];
            for (int i = 0; i < 0x400; i++) characters[i] = block + i;
            String text = new String(characters, 0, 0x400);
            add(text.toUpperCase());
            add(text.toLowerCase());
        }
        System.out.println("all " + hash);
        System.out.println("ab\u00df".toUpperCase(Locale.ROOT) + "AB\u0130".toLowerCase(Locale.US) + "i".toUpperCase(Locale.UK) + "I".toLowerCase(Locale.ENGLISH));
        String[] words = {"", "a", "A", "b", "ab", "AB", "abc", "\u0130", "i", "\u0131", "I", "\u03c2", "\u03c3", "\u03a3", "\u00df", "\u00ff", "SS", "\u212a", "k", "_", "[",
            "\ud801\udc28", "\ud801\udc00", "\ud801", "\udc28", "x\ud801\udc28", "x\ud801\udc00", "\ud83a\udd22", "\ud83a\udd00", "\ud801\ud801\udc00", "\ud801\udc28z"};
        for (String a : words) {
            for (String b : words) compare(a, b);
        }
        System.out.println("xxABCxx".regionMatches(true, 2, "abcd", 0, 3) + " " + "xxABCxx".regionMatches(true, 2, "abcd", 0, 4) + " " + "ABC".regionMatches(true, 1, "abc", 0, 2)
            + " " + "ABC".regionMatches(true, -1, "abc", 0, 1) + " " + "ABC".regionMatches(true, 0, "abc", -1, 1) + " " + "ABC".regionMatches(true, 0, "abc", 0, 4)
            + " " + "ABC".regionMatches(true, 0, "abc", -1, 0) + " " + "ABC".regionMatches(true, 0, "abc", 4, 0) + " " + "ABC".regionMatches(true, 3, "abc", 3, 0) + " " + "ABC".regionMatches(true, 4, "abc", 0, 0) + " " + "ABC".regionMatches(true, 5, "abc", 0, -2)
            + " " + "ABC".regionMatches(true, 0, "abc", 0, Integer.MIN_VALUE) + " " + "ABC".regionMatches(true, Integer.MAX_VALUE, "abc", 0, Integer.MAX_VALUE));
        // Only the second half of each pair is compared, but the pairs differ.
        System.out.println("\ud801\udc28".regionMatches(true, 1, "\ud801\udc00", 1, 1) + " " + "\ud801\udc28".regionMatches(true, 0, "\ud801\udc00", 0, 1));
        nulls();
        sigmas();
    }
}
