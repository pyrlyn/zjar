package com.example;

import java.text.AttributedString;
import java.text.Bidi;
import java.text.StringCharacterIterator;
import java.util.Arrays;
import java.util.Random;
import java.util.function.Supplier;

/** Texts with parts from left to right and from right to left. */
public class Main {
    private static final int[] SOME = {
        'a', 'b', '1', '2', ' ', '+', ',', '%', '(', ')', '[', ']', '\n', '\r', '\t', 0x2029, 0x5D0, 0x5D1, 0x627, 0x661, 0x301, 0xAD, 0x2329, 0x232A, 0x3008, 0x3009,
        0x10800, 0x1F600, 0xD800, 0xDC00, 0x202A, 0x202B, 0x202C, 0x202D, 0x202E, 0x2066, 0x2067, 0x2068, 0x2069
    };
    private static final int[] FLAGS = {
        Bidi.DIRECTION_LEFT_TO_RIGHT, Bidi.DIRECTION_RIGHT_TO_LEFT, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT, Bidi.DIRECTION_DEFAULT_RIGHT_TO_LEFT, 7
    };

    private static String attempt(Supplier<Object> action) {
        try {
            return String.valueOf(action.get());
        } catch (NullPointerException e) {
            return "NullPointerException";
        } catch (RuntimeException e) {
            return e.toString();
        }
    }

    private static String describe(Bidi bidi, boolean hasRuns) {
        StringBuilder all = new StringBuilder();
        all.append(bidi.isMixed() ? 'm' : '-').append(bidi.isLeftToRight() ? 'l' : '-').append(bidi.isRightToLeft() ? 'r' : '-').append(bidi.baseIsLeftToRight() ? 'b' : '-');
        all.append(bidi.getBaseLevel()).append(' ').append(bidi.getLength()).append(" [");
        for (int i = -1; i <= bidi.getLength(); i++) all.append(bidi.getLevelAt(i)).append(' ');
        all.append(']');
        for (int i = 0; i < bidi.getRunCount(); i++) {
            all.append(' ').append(bidi.getRunStart(i)).append('-').append(bidi.getRunLimit(i));
            if (hasRuns) all.append(':').append(bidi.getRunLevel(i));
        }
        return all.toString();
    }

    private static void show(String text) {
        StringBuilder codes = new StringBuilder();
        for (char c : text.toCharArray()) codes.append(c > ' ' && c < 127 ? "" + c : "<" + Integer.toHexString(c) + ">");
        System.out.println(codes);
        for (int flags : FLAGS) {
            Bidi bidi = new Bidi(text, flags);
            System.out.println("  " + flags + ": " + describe(bidi, true));
            System.out.println("    " + attempt(bidi::toString));
        }
    }

    private static void errors() {
        System.out.println(attempt(() -> new Bidi((String) null, 0)) + ' ' + attempt(() -> new Bidi(null)));
        char[] text = "ab \u05d0\u05d1".toCharArray();
        System.out.println(attempt(() -> new Bidi(null, 0, null, 0, 1, 0)));
        System.out.println(attempt(() -> new Bidi(text, 0, null, 0, -1, 0)));
        System.out.println(attempt(() -> new Bidi(text, -1, null, 0, 1, 0)));
        System.out.println(attempt(() -> new Bidi(text, 2, null, 0, 4, 0)));
        System.out.println(attempt(() -> new Bidi(text, 1, new byte[3], 1, 3, 0)));
        System.out.println(attempt(() -> new Bidi(text, 1, new byte[3], -1, 3, 0)));
        System.out.println(attempt(() -> new Bidi(text, 1, new byte[] {2, 2, 2, 1}, 1, 3, 0)));
        System.out.println(attempt(() -> new Bidi(text, 0, new byte[] {2, 2, 0, 1, 1}, 0, 5, 1)));
        System.out.println(attempt(() -> new Bidi(text, 0, new byte[] {2, -1, 126, 1, 1}, 0, 5, 1)));
        Bidi bidi = new Bidi("ab \u05d0\u05d1 cd", 0);
        for (int[] range : new int[][] {{-1, 2}, {8, 8}, {0, 9}, {3, -1}, {0, 8}, {3, 5}, {3, 6}}) {
            System.out.println(attempt(() -> describe(bidi.createLineBidi(range[0], range[1]), true)));
        }
        System.out.println(attempt(() -> bidi.createLineBidi(2, 2)) + ' ' + attempt(() -> bidi.createLineBidi(4, 2)));
        System.out.println(attempt(() -> bidi.createLineBidi(0, 3).createLineBidi(0, 9)));
        for (int run = -1; run <= bidi.getRunCount() + 1; run++) {
            int at = run;
            System.out.println(run + ": " + attempt(() -> bidi.getRunLevel(at)) + ' ' + attempt(() -> bidi.getRunStart(at)) + ' ' + attempt(() -> bidi.getRunLimit(at)));
        }
        System.out.println(attempt(() -> Bidi.requiresBidi(null, 0, 0)) + ' ' + attempt(() -> Bidi.requiresBidi(text, 3, 2)) + ' ' + attempt(() -> Bidi.requiresBidi(text, 0, 6)));
        System.out.println(Bidi.requiresBidi(text, 0, 3) + " " + Bidi.requiresBidi(text, 0, 4));
        String[] parts = {"0", "1", "2", "3"};
        for (int[] of : new int[][] {{-1, 0, 2}, {4, 0, 2}, {0, -1, 2}, {0, 4, 2}, {0, 0, -1}, {0, 2, 3}, {2, 0, 4}, {0, 1, 3}}) {
            System.out.println(attempt(() -> {
                Bidi.reorderVisually(new byte[] {1, 1, 2, 0}, of[0], parts, of[1], of[2]);
                return Arrays.toString(parts);
            }));
        }
        System.out.println(attempt(() -> {
            Bidi.reorderVisually(new byte[] {1, -1}, 0, parts, 0, 2);
            return "";
        }) + attempt(() -> {
            Bidi.reorderVisually(null, 0, parts, 0, 2);
            return "";
        }) + attempt(() -> {
            Bidi.reorderVisually(new byte[1], 0, null, 0, 2);
            return "";
        }));
        var iterator = new AttributedString("a\u05d0\u05d1 1").getIterator(null, 1, 5);
        iterator.setIndex(3);
        System.out.println(describe(new Bidi(iterator), true) + ' ' + iterator.getIndex());
    }

    private static String random(Random random, int kinds, int most) {
        int[] few = random.ints(5, 0, kinds).toArray();
        StringBuilder text = new StringBuilder();
        for (int i = random.nextInt(most); i > 0; i--) text.appendCodePoint(SOME[few[random.nextInt(5)]]);
        return text.toString();
    }

    private static void texts() {
        Random random = new Random(17);
        int hash = 0;
        for (int i = 1; i <= 6000; i++) {
            String text = random(random, random.nextInt(3) == 0 ? SOME.length : 30, i % 50 == 0 ? 60 : 10);
            Bidi bidi = new Bidi(text, FLAGS[random.nextInt(5)]);
            hash = 31 * hash + describe(bidi, true).hashCode();
            boolean isOverridden = text.indexOf(0x202D) >= 0 || text.indexOf(0x202E) >= 0;
            if (!isOverridden && !text.isEmpty()) hash = 31 * hash + bidi.toString().hashCode();
            if (!text.isEmpty()) {
                int from = random.nextInt(text.length());
                int to = from + 1 + random.nextInt(text.length() - from);
                boolean isParagraph = text.chars().noneMatch(c -> c == '\n' || c == '\r' || c == 0x2029);
                hash = 31 * hash + describe(bidi.createLineBidi(from, to), isParagraph).hashCode();
            }
            if (i % 500 == 0) System.out.println(i + " " + Integer.toHexString(hash));
        }
    }

    private static void embeddings() {
        Random random = new Random(18);
        int hash = 0;
        for (int i = 1; i <= 3000; i++) {
            char[] text = random(random, 21, i % 50 == 0 ? 40 : 10).replaceAll("[\n\r\u2029]", ".").toCharArray();
            byte[] levels = new byte[text.length];
            for (int n = 0; n < levels.length; n++) levels[n] = n > 0 && random.nextBoolean() ? levels[n - 1] : (byte) (random.nextInt(5) - 2);
            int flags = FLAGS[random.nextInt(4)];
            hash = 31 * hash + attempt(() -> describe(new Bidi(text, 0, levels, 0, text.length, flags), true)).hashCode();
            if (i % 500 == 0) System.out.println(i + " " + Integer.toHexString(hash));
        }
    }

    private static void order() {
        Random random = new Random(19);
        int hash = 0;
        for (int i = 1; i <= 3000; i++) {
            byte[] levels = new byte[1 + random.nextInt(9)];
            Integer[] parts = new Integer[levels.length];
            for (int n = 0; n < levels.length; n++) {
                levels[n] = (byte) random.nextInt(5);
                parts[n] = n;
            }
            Bidi.reorderVisually(levels, 0, parts, 0, parts.length);
            hash = 31 * hash + Arrays.hashCode(parts);
            if (i % 1000 == 0) System.out.println(i + " " + Integer.toHexString(hash));
        }
    }

    private static void classes() {
        int hash = 0;
        for (int c = 0; c < 0x110000; c += c < 0x3000 || c >= 0xFB00 && c < 0x11000 || c >= 0x1E800 && c < 0x1F000 ? 1 : 97) {
            if (c >= 0xD800 && c < 0xE000) continue;
            hash = 31 * hash + new Bidi("\u05d0" + Character.toString(c) + "1+1", c & 1).toString().hashCode();
            if (c < 0x10000) hash = 31 * hash + (Bidi.requiresBidi(new char[] {(char) c}, 0, 1) ? 1 : 0);
        }
        System.out.println(Integer.toHexString(hash));
    }

    public static void main(String[] args) {
        show("");
        show("abc");
        show("abc \u05d0\u05d1\u05d2 123");
        show("\u05d0\u05d1 (abc) 1,234.5%");
        show("\u0627 1+2 \u0661.\u0662 x");
        show("a\n\u05d0 b\n1");
        show("a \u202b\u05d0 b\u202c \u2067c \u05d1\u2069 \ud802\udc00 \u202e12\u202c");
        errors();
        texts();
        embeddings();
        order();
        classes();
    }
}
