package com.example;

public final class Main {
    static String kept;

    // Never a constant.
    static String text(String start, int number) {
        return new StringBuilder(start).append(number).toString();
    }

    static void constants() {
        String hello = new StringBuilder("he").append("llo").toString();
        System.out.println((hello == "hello") + " " + (hello.intern() == "hello") + " " + (hello.intern() == hello) + " " + ("hello".intern() == "hello"));
        System.out.println(new String("").intern() == "");
        String accents = new StringBuilder("\u00e9\u0416").append("\ud83d\ude00\0").toString();
        System.out.println(accents.intern() == "\u00e9\u0416\ud83d\ude00\0");
        System.out.println(new StringBuilder("com.example.").append("Main").toString().intern() == Main.class.getName());
        // Two texts with the same hash.
        System.out.println((new StringBuilder("A").append('a').toString().intern() == "Aa") + " " + (new StringBuilder("B").append('B').toString().intern() == "BB") + " " + ("Aa" == "BB"));
        try {
            hello = null;
            hello.intern();
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }

    static void others() {
        String first = text("other", 1);
        String second = text("other", 1);
        System.out.println((first.intern() == first) + " " + (second.intern() == first) + " " + (second.intern() == second) + " " + (first == second));
        kept = first.intern();
        first = second = null;
        System.out.println((text("other", 1).intern() == kept) + " " + kept);
        kept = null;
        // The other object is gone, so a new one can take its place.
        String third = text("other", 1);
        System.out.println(third.intern() == third.intern());
    }

    static void many() {
        String[] all = new String[1000];
        for (int i = 0; i < all.length; i++) all[i] = text("number ", i).intern();
        int same = 0;
        for (int i = 0; i < all.length; i++) {
            if (text("number ", i).intern() == all[i]) same++;
            // Every third one is given up while the others stay.
            if (i % 3 == 0) all[i] = null;
        }
        System.out.println(same);
        same = 0;
        for (int i = all.length - 1; i >= 0; i--) {
            String again = text("number ", i).intern();
            if (all[i] == null ? again == text("number ", i).intern() : again == all[i]) same++;
        }
        System.out.println(same);
        // None of these is kept.
        int length = 0;
        for (int i = 0; i < 20000; i++) length += text("passing ", i).intern().length();
        System.out.println(length);
    }

    public static void main(String[] args) {
        constants();
        others();
        many();
        constants();
    }
}
