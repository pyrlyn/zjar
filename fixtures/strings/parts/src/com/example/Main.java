package com.example;

/** The methods of `String` that make another string or a `char[]`. */
public final class Main {
    static final String[] TEXTS = {
        "", "a", " a ", "  ", "banana", "\t\u001F\u2003x \u3000\n", "\u00A0b\u2007", "\u0416an\u0416", "x\uD83D\uDE00y",
        "\u1680\u2028\u2029\u205F", "\u0001c\u0085", "aaaaa", "\u202F\u180E", "\u200B", "\0 ",
    };
    static final int[] INDEXES = {Integer.MIN_VALUE, -1, 0, 1, 2, 3, 5, 6, Integer.MAX_VALUE};

    static String quote(String s) {
        String out = "";
        for (int i = 0; i < s.length(); i++) out += (int) s.charAt(i) + ",";
        return out;
    }

    // Java often gives the same string or the constant "" back.
    static void part(String from, String s) {
        System.out.println(quote(s) + " " + (s == from) + " " + (s == ""));
    }

    static void cut(String s, int begin, int end) {
        try {
            part(s, s.substring(begin, end));
            CharSequence other = s.subSequence(begin, end);
            System.out.println(other.length());
        } catch (IndexOutOfBoundsException e) {
            System.out.println(e);
        }
    }

    static void chars(String s, int begin, int end, char[] into, int at) {
        try {
            s.getChars(begin, end, into, at);
            System.out.println(quote(String.valueOf(into)));
        } catch (IndexOutOfBoundsException | NullPointerException e) {
            System.out.println(e);
        }
        try {
            System.out.println(quote(String.valueOf(into, begin, end)) + quote(String.copyValueOf(into, begin, end)));
        } catch (IndexOutOfBoundsException | NullPointerException e) {
            System.out.println(e);
        }
    }

    static void repeated(String s, int count) {
        try {
            part(s, s.repeat(count));
        } catch (IllegalArgumentException e) {
            System.out.println(e);
        }
    }

    static void replaced(String s, CharSequence from, CharSequence to) {
        try {
            part(s, s.replace(from, to));
        } catch (NullPointerException e) {
            System.out.println(e);
        }
    }

    static void joined(CharSequence by, CharSequence... elements) {
        try {
            System.out.println(quote(String.join(by, elements)));
        } catch (NullPointerException e) {
            System.out.println(e);
        }
    }

    // Of an empty string that is not the constant.
    static void empty(String s) {
        part(s, s.trim());
        part(s, s.strip());
        part(s, s.stripLeading());
        part(s, s.stripTrailing());
        part(s, s.substring(0));
        part(s, s.repeat(1));
        part(s, s.repeat(2));
        part(s, s.replace('a', 'b'));
        part(s, s.replace("a", "b"));
        part(s, s.replace("", ""));
        part(s, String.join("-", s));
        part(s, String.copyValueOf(s.toCharArray()));
    }

    public static void main(String[] args) {
        empty(String.valueOf(new char[0]));
        for (int c = 0; c <= 0xFFFF; c++) {
            String s = String.valueOf((char) c);
            if (s.isBlank() || s.trim().isEmpty()) System.out.println(c + " " + s.isBlank() + s.strip().isEmpty() + s.trim().isEmpty());
        }
        for (String s : TEXTS) {
            part(s, s.trim());
            part(s, s.strip());
            part(s, s.stripLeading());
            part(s, s.stripTrailing());
            System.out.println(s.isBlank());
            for (int i : INDEXES) {
                try {
                    part(s, s.substring(i));
                } catch (IndexOutOfBoundsException e) {
                    System.out.println(e);
                }
                for (int j : INDEXES) cut(s, i, j);
            }
            for (int i = -2; i < 4; i++) repeated(s, i);
            part(s, s.replace('a', 'b'));
            part(s, s.replace('a', 'a'));
            part(s, s.replace('q', 'b'));
            part(s, s.replace('\uD83D', '\u0416'));
            for (String from : TEXTS) {
                replaced(s, from, "");
                replaced(s, from, "-");
                replaced(s, from, "\u0416--");
                replaced(s, from, from);
            }
            replaced(s, "aa", "a");
            replaced(s, "an", "nan");
            char[] all = s.toCharArray();
            System.out.println(all.length + quote(String.copyValueOf(all)) + (s.toCharArray() == all));
        }
        for (int i : INDEXES) {
            for (int j : INDEXES) {
                for (int at : INDEXES) chars("banana", i, j, new char[5], at);
            }
        }
        chars("banana", 0, 1, null, 0);
        chars("banana", 2, 1, null, 0);
        replaced("text", null, "a");
        replaced("text", "a", null);
        joined("-");
        joined("-", "a");
        joined("-", "a", "b", "\u0416");
        joined("", "a", "", "b", null);
        joined(null, "a", "b");
        joined("-", (CharSequence[]) null);
        String[] texts = {"x", "y"};
        System.out.println(String.join(", ", texts));
    }
}
