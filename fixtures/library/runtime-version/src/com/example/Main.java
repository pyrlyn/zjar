package com.example;

import java.util.Random;

/** Texts of versions, right and wrong ones, and their order. */
public final class Main {
    private static String show(String text) {
        try {
            Runtime.Version v = Runtime.Version.parse(text);
            return v + " " + v.version() + " " + v.pre() + " " + v.build() + " " + v.optional() + " " + v.feature() + " " + v.interim() + " " + v.update() + " " + v.patch() + " " + v.hashCode();
        } catch (IllegalArgumentException | NullPointerException e) {
            return e.toString();
        }
    }

    public static void main(String[] args) {
        String[] texts = {"17", "17.0.2", "17.0.0", "0", "01", "1.0.1", "1.1.0", "17-ea", "17-ea+1", "17+1", "17+1-x.y-z", "17+-x", "17+", "17-+1", "17-ea-x", "17-ea+-x", "17-ea+", "17+01", "17+0", "17-a.b", "17--x", "", "17 ", " 17", "17.", ".17", "1..2", "17.00.1",
            "99999999999", "1.99999999999", "1.2.3.4.5", "17-ea+1-", "17-1", "17+x", "17-ea+x", "17-0+1", "17-\u00e9", "17+99999999999", "17-", "17+-", "17-ea-", "17-ea--", "17.0.2-ea+3-opt", "x", "-", "+", "+1", null};
        for (String text : texts) System.out.println("[" + text + "] " + show(text));

        Random random = new Random(17);
        for (int i = 0; i < 3000; i++) {
            StringBuilder text = new StringBuilder();
            if (random.nextInt(4) != 0) text.append(1 + random.nextInt(20));
            for (int left = random.nextInt(9); left > 0; left--) text.append("0129.-+aZ.-+".charAt(random.nextInt(12)));
            System.out.println("[" + text + "] " + show(text.toString()));
        }

        String[] ordered = {"17", "20", "17-ea", "17-1", "17-10", "17-9", "17-ab", "17-99999999999999999999", "17-099", "17+1", "17+7", "17-ea+1", "17+1-a", "17+1-c", "17+-a", "17.0.1", "17.0.1.0.1", "17.5", "18"};
        for (String one : ordered) {
            Runtime.Version v = Runtime.Version.parse(one);
            StringBuilder line = new StringBuilder(one);
            for (String two : ordered) {
                Runtime.Version w = Runtime.Version.parse(two);
                line.append(' ').append(v.compareTo(w)).append('/').append(v.compareToIgnoreOptional(w)).append(v.equals(w) ? "=" : "").append(v.equalsIgnoreOptional(w) ? "~" : "");
            }
            System.out.println(line);
        }
        Runtime.Version one = Runtime.Version.parse("1");
        System.out.println(one.equals(null) + " " + one.equals("1") + " " + one.equalsIgnoreOptional(null));
        for (Runnable wrong : new Runnable[] {() -> one.version().add(1), () -> one.compareTo(null), () -> one.compareToIgnoreOptional(null)}) {
            try {
                wrong.run();
            } catch (RuntimeException e) {
                System.out.println(e);
            }
        }
        System.out.println(Runtime.version().feature() + " " + Runtime.version().version().get(0));
    }
}
