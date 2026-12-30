package com.example;

import java.text.CollationElementIterator;
import java.text.CollationKey;
import java.text.ParseException;
import java.text.RuleBasedCollator;
import java.util.HexFormat;
import java.util.Random;

/** Collators with random rules, and what they make of random texts in each strength and decomposition. */
public class Main {
    private static final String[] LETTERS = {
        "a", "b", "c", "d", "ch", "ab", "abc", "bc", "A", "B", "\u00e4", "\u00e1", "\u01fa", "\u0301", "\u0308", "\u0323", "\u0345", "a\u0301", "e\u0301", "\u1ebf", "e",
        "\ud83d\ude00", "\ud834\udd5e", "\uac00", "\u1100", "\u1161", "\ufb01", "f", "i", "\u226f", "\u0344", "\u212b", "'@'", "'!'", "' '", "'<'", "\0", "\uffff", "\ue000"
    };
    /** Vowels that are written before their consonant and read after it. */
    private static final String[] THAI = {"\u0e40", "\u0e01", "\u0ec0", "\u0e81", "a", "\u0e01b", "\u0e40a", "\u0e48", "\u0301", "\u00e1"};
    private static final String[] FEW = {"a", "b", "c", "d", "x", "y", "\u00e1", "\u0301", "\u0308"};
    /** Java takes some of these for others. */
    private static final String[] HIGH = {"a", "\ud8c0\udc61", "\ud8c0\udc62", "b", "ab", "\u0301", "\udbc0\udc61", "\u00e1", "\ud8c0\udce1", "\ud800", "\udc00", "x"};

    private static String text(Random random, String[] letters) {
        StringBuilder all = new StringBuilder();
        for (int i = random.nextInt(6); i > 0; i--) all.append(letters[random.nextInt(letters.length)].replace("'", ""));
        return all.toString();
    }

    private static String rules(Random random, String[] letters) {
        StringBuilder all = new StringBuilder();
        int count = 1 + random.nextInt(12);
        int few = random.nextInt(3) == 0 ? 6 : letters.length;
        for (int i = 0; i < count; i++) {
            if (random.nextInt(20) == 0) all.append('@');
            all.append("<<<;;,,=&".charAt(random.nextInt(i == 0 ? 8 : 9)));
            if (random.nextInt(12) == 0) all.append(' ');
            for (int k = random.nextInt(6) == 0 ? 2 : 1; k > 0; k--) all.append(letters[random.nextInt(few)]);
            if (random.nextInt(12) == 0) all.append('/').append(letters[random.nextInt(few)]);
            if (random.nextInt(60) == 0) all.append("@!'+^\u00a0".charAt(random.nextInt(6)));
        }
        if (random.nextInt(8) == 0) all.append(random.nextBoolean() ? '@' : '!');
        for (int i = 0; i < all.length(); i++) if (Character.isSurrogate(all.charAt(i))) all.setCharAt(i, 'g');
        return all.toString();
    }

    private static void step(StringBuilder to, CollationElementIterator all, boolean forward) {
        to.append(forward ? '>' : '<').append(Integer.toHexString(forward ? all.next() : all.previous())).append('@').append(all.getOffset()).append(' ');
    }

    private static String orders(RuleBasedCollator collator, String text, Random random) {
        StringBuilder to = new StringBuilder();
        CollationElementIterator all = collator.getCollationElementIterator(text);
        for (int order = 0, i = 0; order != CollationElementIterator.NULLORDER && i < 40; i++) {
            order = all.next();
            to.append(Integer.toHexString(order)).append('@').append(all.getOffset()).append('/').append(all.getMaxExpansion(order)).append(' ');
        }
        all.setOffset(text.length());
        for (int i = 0; i < 8; i++) step(to, all, false);
        all.reset();
        for (int i = 0; i < 10; i++) step(to, all, random.nextInt(3) != 0);
        for (int i = 0; i < 5; i++) {
            int offset = random.nextInt(text.length() + 1);
            all.setOffset(offset);
            to.append(offset).append(':').append(all.getOffset());
            boolean forward = random.nextBoolean();
            for (int k = 0; k < 3; k++) step(to, all, forward);
        }
        return to.toString();
    }

    private static String line(String text) {
        StringBuilder all = new StringBuilder();
        for (char c : text.toCharArray()) if (c >= ' ' && c < 0x7F) all.append(c); else all.append(String.format("{%x}", (int) c));
        return all.toString();
    }

    public static void main(String[] args) {
        int made = 0;
        for (int i = 0; i < 1600; i++) {
            Random random = new Random(i);
            String[] letters = i % 4 == 0 ? LETTERS : i % 4 == 1 ? THAI : i % 4 == 2 ? FEW : HIGH;
            String rules = rules(random, letters);
            StringBuilder all = new StringBuilder();
            try {
                RuleBasedCollator collator = new RuleBasedCollator(rules);
                made++;
                for (int k = 0; k < 12; k++) {
                    collator.setStrength(random.nextInt(4));
                    collator.setDecomposition(random.nextInt(3));
                    String a = text(random, letters);
                    String b = text(random, letters);
                    CollationKey key = collator.getCollationKey(a);
                    CollationKey other = collator.getCollationKey(b);
                    all.append(collator.compare(a, b)).append(' ').append(key.compareTo(other)).append(' ').append(HexFormat.of().formatHex(key.toByteArray())).append(' ').append(key.hashCode()).append(' ');
                    all.append(orders(collator, a, random)).append('\n');
                }
            } catch (ParseException e) {
                all.append(e.getMessage()).append(" at ").append(e.getErrorOffset());
            }
            // The first ones in full, so that a difference says where it is.
            System.out.println(line(rules) + ' ' + (i < 40 || all.length() < 200 ? line(all.toString()) : Integer.toHexString(all.toString().hashCode())));
        }
        System.out.println(made);
    }
}
