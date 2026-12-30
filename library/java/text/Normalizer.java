package java.text;

import java.util.Arrays;

public final class Normalizer {
    public enum Form {
        NFD,
        NFC,
        NFKD,
        NFKC
    }

    /** All characters before this one stay in each form, and never change those before them. */
    private static final int FIRST = 0xA0;

    private static final int HANGUL = 0xAC00;
    private static final int LEADS = 0x1100;
    private static final int VOWELS = 0x1161;
    /** The one before the first. */
    private static final int TRAILS = 0x11A7;
    private static final int VOWEL_COUNT = 21;
    private static final int TRAIL_COUNT = 28;
    private static final int HANGUL_COUNT = 19 * VOWEL_COUNT * TRAIL_COUNT;

    private Normalizer() {}

    /** The parts of characters. */
    private static final class Parts {
        static final Parts CANONICAL = new Parts(NormalizerTable.CANONICAL);

        private final String text;
        private int[] characters = new int[4096];
        /** Where the number of the chars is. */
        private int[] places = new int[4096];

        Parts(String text) {
            this.text = text;
            int count = 0;
            for (int at = 0; at < text.length(); count++) {
                int c = text.codePointAt(at);
                at += Character.charCount(c);
                characters[count] = c;
                places[count] = at;
                at += 1 + text.charAt(at);
            }
            characters = Arrays.copyOf(characters, count);
            places = Arrays.copyOf(places, count);
        }

        /** Adds those of `c`. False if it has none. */
        boolean add(StringBuilder to, int c) {
            int found = Arrays.binarySearch(characters, c);
            if (found < 0) return false;
            int at = places[found];
            to.append(text, at + 1, at + 1 + text.charAt(at));
            return true;
        }
    }

    /** Only for the forms with a K. */
    private static final class Compatible {
        static final Parts PARTS = new Parts(NormalizerTable.COMPATIBLE);
    }

    private static final class Marks {
        private static final int[] CHARACTERS = new int[1024];
        private static final byte[] CLASSES = new byte[1024];

        static {
            long[] all = new long[1024];
            int count = 0;
            int number = 1;
            for (int at = 0; at < NormalizerTable.MARKS.length(); ) {
                int c = NormalizerTable.MARKS.codePointAt(at);
                at += Character.charCount(c);
                if (c == 0) {
                    number++;
                } else {
                    all[count++] = (long) c << 8 | number;
                }
            }
            Arrays.sort(all, 0, count);
            Arrays.fill(CHARACTERS, Integer.MAX_VALUE);
            for (int i = 0; i < count; i++) {
                CHARACTERS[i] = (int) (all[i] >> 8);
                CLASSES[i] = (byte) all[i];
            }
        }

        /** Not the number of Unicode, but in the same order. 0 for what never changes places. */
        static int of(int c) {
            if (c < 0x300) return 0;
            int found = Arrays.binarySearch(CHARACTERS, c);
            return found < 0 ? 0 : CLASSES[found];
        }
    }

    private static final class Pairs {
        private static final long[] BOTH;
        private static final int[] MADE;

        static {
            int[] all = NormalizerTable.PAIRS.codePoints().toArray();
            BOTH = new long[all.length / 3];
            MADE = new int[all.length / 3];
            for (int i = 0; i < MADE.length; i++) {
                BOTH[i] = (long) all[3 * i] << 32 | all[3 * i + 1];
                MADE[i] = all[3 * i + 2];
            }
        }

        /** What the two make, or -1. */
        static int of(int a, int b) {
            if (a >= LEADS && a < LEADS + 19 && b >= VOWELS && b < VOWELS + VOWEL_COUNT) return HANGUL + ((a - LEADS) * VOWEL_COUNT + b - VOWELS) * TRAIL_COUNT;
            if (a >= HANGUL && a < HANGUL + HANGUL_COUNT) return (a - HANGUL) % TRAIL_COUNT == 0 && b > TRAILS && b < TRAILS + TRAIL_COUNT ? a + b - TRAILS : -1;
            int found = Arrays.binarySearch(BOTH, (long) a << 32 | b);
            return found < 0 ? -1 : MADE[found];
        }
    }

    public static String normalize(CharSequence src, Form form) {
        if (src == null || form == null) throw new NullPointerException();
        String text = src.toString();
        int start = 0;
        while (start < text.length() && text.charAt(start) < FIRST) start++;
        if (start == text.length()) return text;
        int[] all = order(apart(text, form == Form.NFKD || form == Form.NFKC));
        int count = form == Form.NFC || form == Form.NFKC ? together(all) : all.length;
        return new String(all, 0, count);
    }

    public static boolean isNormalized(CharSequence src, Form form) {
        return normalize(src, form).contentEquals(src);
    }

    /** The characters that have canonical parts, except Hangul, in their order. */
    static int[] composed() {
        return Parts.CANONICAL.characters;
    }

    /** Whether no mark after `c` can move before it. */
    static boolean isStart(int c, boolean compatible) {
        return c < FIRST || Marks.of(apart(new String(Character.toChars(c)), compatible).codePointAt(0)) == 0;
    }

    private static String apart(String text, boolean compatible) {
        StringBuilder all = new StringBuilder(text.length() + 16);
        for (int at = 0; at < text.length(); ) {
            int c = text.codePointAt(at);
            at += Character.charCount(c);
            if (c < FIRST) {
                all.append((char) c);
            } else if (c >= HANGUL && c < HANGUL + HANGUL_COUNT) {
                int number = c - HANGUL;
                all.append((char) (LEADS + number / (VOWEL_COUNT * TRAIL_COUNT))).append((char) (VOWELS + number / TRAIL_COUNT % VOWEL_COUNT));
                if (number % TRAIL_COUNT != 0) all.append((char) (TRAILS + number % TRAIL_COUNT));
            } else if (!(compatible && Compatible.PARTS.add(all, c)) && !Parts.CANONICAL.add(all, c)) {
                all.appendCodePoint(c);
            }
        }
        return all.toString();
    }

    /** The characters, with the marks after each letter in the order of their classes. */
    private static int[] order(String text) {
        int[] all = text.codePoints().toArray();
        long[] marks = null;
        for (int i = 0; i < all.length; i++) {
            if (Marks.of(all[i]) == 0) continue;
            int end = i + 1;
            while (end < all.length && Marks.of(all[end]) != 0) end++;
            if (end - i > 1) {
                // The place in the text makes this keep the order within a class.
                if (marks == null || marks.length < end - i) marks = new long[Math.max(16, end - i)];
                for (int k = i; k < end; k++) marks[k - i] = (long) Marks.of(all[k]) << 56 | (long) (k - i) << 24 | all[k];
                Arrays.sort(marks, 0, end - i);
                for (int k = i; k < end; k++) all[k] = (int) marks[k - i] & 0xFFFFFF;
            }
            i = end;
        }
        return all;
    }

    /** Puts them together in place, and gives how many are left. */
    private static int together(int[] all) {
        int count = 0;
        int starter = -1;
        int last = 0;
        for (int c : all) {
            int its = Marks.of(c);
            // A mark of the same class, or anything after a letter that is not beside it, stands between the two.
            if (starter >= 0 && (count - 1 == starter || last != 0 && last < its)) {
                int made = Pairs.of(all[starter], c);
                if (made >= 0) {
                    all[starter] = made;
                    continue;
                }
            }
            if (its == 0) starter = count;
            last = its;
            all[count++] = c;
        }
        return count;
    }
}
