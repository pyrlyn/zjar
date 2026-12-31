package com.example;

import java.text.Normalizer;
import java.text.Normalizer.Form;
import java.util.Random;

/** The four forms of Unicode for every character, for pairs of marks and for random texts. */
public final class Main {
    private static String codes(CharSequence text) {
        StringBuilder all = new StringBuilder();
        text.codePoints().forEach(c -> all.append(Integer.toHexString(c)).append(' '));
        return all.toString().trim();
    }

    private static void show(String text) {
        System.out.print(codes(text));
        for (Form form : Form.values()) System.out.print(" | " + codes(Normalizer.normalize(text, form)) + (Normalizer.isNormalized(text, form) ? " =" : ""));
        System.out.println();
    }

    private static void fails(String what, Runnable work) {
        try {
            work.run();
            System.out.println(what + ": nothing");
        } catch (RuntimeException e) {
            System.out.println(what + ": " + e.getClass().getName());
        }
    }

    private static long hash(long before, String text) {
        for (int i = 0; i < text.length(); i++) before = before * 31 + text.charAt(i);
        return before * 31 + text.length();
    }

    public static void main(String[] args) {
        for (Form form : Form.values()) System.out.println(form + " " + form.ordinal() + " " + Form.valueOf(form.name()));
        for (String text : new String[] {
            "", "plain", "\u00e4\u00f6\u00fc", "a\u0308o\u0308", "\u1e69", "s\u0307\u0323", "\u1e9b\u0323", "\ufb01 \u2460 \uff21 \u00bd",
            "\uac01", "\u1100\u1161\u11a8", "\uac00\u11a7", "\uac00\u11a8", "\uac01\u11a8", "\u1100\u1161\u0301\u11a8", "\u212b", "\u0344", "\u0958", "\u2126",
            "\ud834\udd5e", "\ud800", "a\udc00\u0301", "\u0301", "\u0301\u0327a", "a\u0327\u0301", "a\u0301\u0301", "e\u0302\u0301", "e\u0301\u0302",
            "\u09c7\u09be", "\u0b47\u0b56\u0b3e", "\ufdfa", "\u3300", "\ud87e\udc00", "\u0f73", "\u0f71\u0f72\u0f74", "a\u0301b\u0327\u0301c",
        }) show(text);
        StringBuilder builder = new StringBuilder("A\u030a");
        System.out.println(codes(Normalizer.normalize(builder, Form.NFC)) + " " + Normalizer.isNormalized(builder, Form.NFD) + " " + builder.length());
        String same = "same";
        System.out.println(Normalizer.normalize(same, Form.NFC).equals(same));
        fails("no text", () -> Normalizer.normalize(null, Form.NFC));
        fails("no form", () -> Normalizer.normalize("a", null));
        fails("is no text", () -> Normalizer.isNormalized(null, Form.NFC));
        fails("is no form", () -> Normalizer.isNormalized("a", null));

        // Every character alone and between others.
        for (Form form : Form.values()) {
            long all = 0;
            int kept = 0;
            for (int c = 0; c <= Character.MAX_CODE_POINT; c++) {
                // Most of these are not used.
                if (c == 0x32000) c = 0xE0000;
                String one = new String(Character.toChars(c));
                all = hash(all, Normalizer.normalize(one, form));
                if (c < 0x3000 || c >= 0xA000 && c < 0xB000 || c >= 0xF900 && c < 0x20000) all = hash(all, Normalizer.normalize("a\u0301" + one + "\u0323\u0301", form));
                if (Normalizer.isNormalized(one, form)) kept++;
            }
            System.out.println(form + " " + Long.toHexString(all) + " " + kept);
        }

        // Letters and marks that change places and come together.
        int[] some = "aAeEoOuUsScCiIyY\u01b7\u0391\u0399\u03b1\u03b9\u03c5\u03c9\u0415\u0438\u0627\u0648\u0928\u09c7\u0b47\u0b92\u0cc6\u0d46\u0dd9\u1025\u1100\u1105\u1161\u1175\u11a8\u11c2\uac00\ud7a3\u3046\u304b\u30cf\u3099\u309a\u0300\u0301\u0302\u0303\u0304\u0306\u0307\u0308\u0309\u030a\u030b\u030c\u030f\u0311\u0313\u0314\u031b\u0323\u0324\u0325\u0326\u0327\u0328\u032d\u032e\u0330\u0331\u0334\u0338\u0342\u0345\u05b0\u05bc\u0653\u0654\u0655\u093c\u09be\u0b56\u0b57\u0cd5\u0d3e\u0dca\u0dcf\u102e\u00e4\u1ea5\u1f84\u212b\ufb2c\ufb01\u2460\ud804\udc99\ud804\udcba\ud834\udd57\ud834\udd65\ud834\udd6e".codePoints().toArray();
        Random random = new Random(17);
        for (Form form : Form.values()) {
            long all = 0;
            for (int i = 0; i < 20_000; i++) {
                StringBuilder text = new StringBuilder();
                for (int k = random.nextInt(12); k >= 0; k--) text.appendCodePoint(some[random.nextInt(some.length)]);
                String made = Normalizer.normalize(text, form);
                all = hash(all, made);
                if (!Normalizer.isNormalized(made, form) || !Normalizer.normalize(made, form).equals(made)) System.out.println("not stable " + codes(text));
            }
            System.out.println(form + " " + Long.toHexString(all));
        }
        for (int i = 0; i < 40; i++) {
            StringBuilder text = new StringBuilder();
            for (int k = random.nextInt(6); k >= 0; k--) text.appendCodePoint(some[random.nextInt(some.length)]);
            show(text.toString());
        }
        String marks = "a" + "\u0301\u0323\u0334".repeat(1000);
        System.out.println(hash(0, Normalizer.normalize(marks, Form.NFC)));
    }
}
