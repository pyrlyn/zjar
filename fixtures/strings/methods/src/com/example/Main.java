package com.example;

public class Main {
    static String field = "field";

    static void ask(String s, int index) {
        try {
            System.out.println((int) s.charAt(index));
        } catch (StringIndexOutOfBoundsException e) {
            System.out.println(e.getMessage());
        }
    }

    static int length(String s) {
        return s.length();
    }

    static boolean isEmpty(String s) {
        return s.isEmpty();
    }

    static char charAt(String s, int index) {
        return s.charAt(index);
    }

    static boolean equal(String s, Object other) {
        return s.equals(other);
    }

    static int hash(String s) {
        return s.hashCode();
    }

    static int compare(String s, String other) {
        return s.compareTo(other);
    }

    static String concat(String s, String other) {
        return s.concat(other);
    }

    static String same(String s) {
        return s.toString();
    }

    static void print(boolean b) {
        System.out.println(b ? 1 : 0);
    }

    static void missing(int which) {
        String none = null;
        try {
            switch (which) {
                case 0 -> System.out.println(length(none));
                case 1 -> print(isEmpty(none));
                case 2 -> System.out.println((int) charAt(none, 0));
                case 3 -> print(equal(none, "a"));
                case 4 -> System.out.println(hash(none));
                case 5 -> System.out.println(compare(none, "a"));
                case 6 -> System.out.println(concat(none, "a"));
                case 7 -> System.out.println(same(none));
                case 8 -> System.out.println(compare("a", none));
                case 9 -> System.out.println(concat("a", none));
                case 10 -> System.out.println(concat("", none));
                case 11 -> print(equal("a", none));
                default -> System.out.println(which);
            }
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }

    // Each step makes a string that nothing else holds.
    static String repeated(String part, int times) {
        String all = "";
        for (int i = 0; i < times; i++) all = all.concat(part);
        return all;
    }

    // Fails while nothing but the call holds the strings.
    static void temporary(int which) {
        String none = null;
        try {
            switch (which) {
                case 0 -> System.out.println((int) concat("temp", "orary").concat("!").charAt(10));
                case 1 -> System.out.println(concat("temp", "orary").compareTo(none));
                case 2 -> System.out.println(concat("temp", "orary").concat(none));
                default -> System.out.println(concat("temp", "orary").concat("").concat("!"));
            }
        } catch (RuntimeException e) {
            System.out.println(e.getMessage());
        }
    }

    static int sum(String s) {
        int sum = 0;
        for (int i = 0; i < s.length(); i++) sum = sum * 7 + s.charAt(i);
        return sum;
    }

    public static void main(String[] args) {
        String[] all = {"", "a", "b", "ab", "abc", "abd", "\0", "\u00ff", "\u0416", "a\u0416", "\u0416a", "\ud83d\ude00", "\ud83d",
                        "\uffff", "AaAa", "BBBB", "zjar compiles Java bytecode to a native program"};
        for (String s : all) {
            System.out.println(s);
            System.out.println(length(s));
            print(isEmpty(s));
            System.out.println(hash(s));
            print(same(s) == s);
            for (int i = -1; i <= length(s) && i < 4; i++) ask(s, i);
            ask(s, Integer.MIN_VALUE);
            ask(s, Integer.MAX_VALUE);
            for (String other : all) {
                System.out.println(compare(s, other));
                print(equal(s, other));
                String both = concat(s, other);
                System.out.println(both);
                System.out.println(length(both));
                print(both == s);
                print(both == other);
                print(equal(both, concat(s, other)));
                System.out.println(hash(both));
            }
            print(equal(s, all));
            print(equal(s, new int[length(s)]));
            print(equal(s, new char[length(s)]));
        }
        for (int i = 0; i <= 12; i++) missing(i);
        for (int i = 0; i < 4; i++) temporary(i);
        // The first difference at each place, in texts of each length up to ten.
        for (int length = 0; length <= 10; length++) {
            String same = "abcdefghij".substring(0, length);
            for (int at = 0; at < length; at++) {
                String other = same.substring(0, at) + "\uffff" + same.substring(at + 1);
                System.out.println(compare(same, other) + " " + compare(other, same) + " " + compare(same, other.substring(0, at)));
            }
        }
        String long1 = repeated("0123456789", 100);
        System.out.println(long1);
        System.out.println(sum(long1));
        System.out.println((int) charAt(long1, 999));
        field = field.concat(field).concat(field);
        System.out.println(field.concat("!").length());
        System.out.println(sum(field));
        String made = field.concat("?");
        String again = made.concat("");
        made = null;
        System.out.println(again);
    }
}
