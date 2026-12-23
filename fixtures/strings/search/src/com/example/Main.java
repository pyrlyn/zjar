package com.example;

/** The methods of `String` that look for something. */
public final class Main {
    static final String[] TEXTS = {
        "", "a", "banana", "ananas", "na", "\u00E9a", "\u0416an\u0416", "x\uD83D\uDE00y\uD83D\uDE00", "\uD83D", "\uDE00\uD83D",
        "aaaa", "aab", "b\0b", "\uDC00\uDC00",
    };
    static final int[] INDEXES = {Integer.MIN_VALUE, -1, 0, 1, 2, 3, 4, 6, 7, Integer.MAX_VALUE};
    static final int[] CHARACTERS = {
        -1, 0, 'a', 'n', 0xE9, 0x416, 0xD83D, 0xDE00, 0xFFFF, 0x1F600, 0x10000, 0x10FFFF, 0x110000, Integer.MIN_VALUE, 'a' + 0x10000,
    };

    static void positions(String s) {
        for (String other : TEXTS) {
            String line = s.indexOf(other) + " " + s.lastIndexOf(other) + " " + s.startsWith(other) + " " + s.endsWith(other)
                    + " " + s.contains(other) + " " + s.regionMatches(0, other, 0, 1);
            for (int i : INDEXES) {
                line += " " + s.indexOf(other, i) + " " + s.lastIndexOf(other, i) + (s.startsWith(other, i) ? " y" : " n");
                for (int j : INDEXES) {
                    for (int n : INDEXES) line += s.regionMatches(i, other, j, n) ? "1" : "0";
                }
            }
            System.out.println(line);
        }
        for (int c : CHARACTERS) {
            String line = s.indexOf(c) + " " + s.lastIndexOf(c);
            for (int i : INDEXES) line += " " + s.indexOf(c, i) + " " + s.lastIndexOf(c, i);
            System.out.println(line);
        }
    }

    static String nothing() {
        return null;
    }

    static void nulls(int which) {
        String s = "text";
        String no = nothing();
        try {
            switch (which) {
                case 0: System.out.println(s.indexOf(no)); break;
                case 1: System.out.println(s.indexOf(no, 1)); break;
                case 2: System.out.println(s.lastIndexOf(no)); break;
                case 3: System.out.println(s.lastIndexOf(no, 1)); break;
                case 4: System.out.println(s.startsWith(no)); break;
                case 5: System.out.println(s.startsWith(no, 0)); break;
                case 6: System.out.println(s.startsWith(no, -1)); break;
                case 7: System.out.println(s.endsWith(no)); break;
                case 8: System.out.println(s.contains(no)); break;
                case 9: System.out.println(s.regionMatches(-1, no, 0, 0)); break;
                case 10: System.out.println(no.indexOf('a')); break;
                case 11: System.out.println(no.contains(s)); break;
                default: System.out.println(no.lastIndexOf(s, 1));
            }
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }

    public static void main(String[] args) {
        for (String s : TEXTS) positions(s);
        for (int i = 0; i < 13; i++) nulls(i);
    }
}
