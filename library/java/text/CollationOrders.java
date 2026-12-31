package java.text;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;

/** The order of each character and string that the rules name. */
final class CollationOrders {
    /** Not in the rules. The same as the end of the text for who reads it, as in Java. */
    static final int NONE = -1;
    /** What comes before the number of a character that is not in the rules. */
    static final int UNKNOWN = 0x7FFF0000;
    /** The high byte of a value that is the number of an expansion. */
    static final int EXPANSIONS = 0x7E;
    /** The high byte of a value that is the number of strings that begin or end with the character. */
    static final int STRINGS = 0x7F;

    /** Those that begin or end with one character. */
    static final class Strings {
        final int character;
        int single;
        /** In characters. */
        int longest = 1;
        /** The order by what follows the character, and by what stands before it. */
        final HashMap<String, Integer> after = new HashMap<>();
        final HashMap<String, Integer> before = new HashMap<>();

        Strings(int character, int single) {
            this.character = character;
            this.single = single;
        }

        int of(StringBuilder rest, boolean forward) {
            Integer found = (forward ? after : before).get(rest.toString());
            return found == null ? NONE : found;
        }
    }

    boolean french;
    /** How many second levels there are without a first one. */
    int accents;
    /** How many third levels. */
    int cases;
    /** Whether a vowel that is written before its consonant is read after it. */
    boolean turnsVowels;
    private final int[][] pages = new int[0x400][];
    private final ArrayList<int[]> expansions = new ArrayList<>();
    private final HashSet<Integer> parts = new HashSet<>();
    private final ArrayList<Strings> strings = new ArrayList<>();

    /** Java 17 has room for 18 bits of a character, and takes a higher one for that with the same low bits. */
    int of(int c) {
        int[] page = pages[c >> 8 & 0x3FF];
        return page == null ? NONE : page[c & 0xFF];
    }

    /** Whether `c` is part of a string. */
    boolean isInString(int c) {
        return parts.contains(c);
    }

    void set(int c, int value) {
        int[] page = pages[c >> 8];
        if (page == null) {
            page = pages[c >> 8] = new int[256];
            Arrays.fill(page, NONE);
        }
        page[c & 0xFF] = value;
    }

    /** That of the character alone. */
    int single(int c) {
        int value = of(c);
        return value != NONE && value >>> 24 == STRINGS ? strings(value).single : value;
    }

    void setSingle(int c, int value) {
        int now = of(c);
        if (now != NONE && now >>> 24 == STRINGS) strings(now).single = value; else set(c, value);
    }

    int[] expansion(int value) {
        return expansions.get(value & 0xFFFFFF);
    }

    int add(int[] expansion) {
        expansions.add(expansion);
        return EXPANSIONS << 24 | expansions.size() - 1;
    }

    ArrayList<int[]> expansions() {
        return expansions;
    }

    Strings strings(int value) {
        return strings.get(value & 0xFFFFFF);
    }

    private Strings stringsOf(int c) {
        int value = of(c);
        if (value != NONE && value >>> 24 == STRINGS) return strings(value);
        Strings made = new Strings(c, value);
        strings.add(made);
        set(c, STRINGS << 24 | strings.size() - 1);
        return made;
    }

    void setString(String text, int value) {
        int first = text.codePointAt(0);
        int last = text.codePointBefore(text.length());
        int count = text.codePointCount(0, text.length());
        for (int at = 0; at < text.length(); at += Character.charCount(text.codePointAt(at))) parts.add(text.codePointAt(at));
        Strings its = stringsOf(first);
        its.longest = Math.max(its.longest, count);
        its.after.put(text.substring(Character.charCount(first)), value);
        its = stringsOf(last);
        its.longest = Math.max(its.longest, count);
        its.before.put(text.substring(0, text.length() - Character.charCount(last)), value);
    }

    int string(String text) {
        int first = text.codePointAt(0);
        int value = of(first);
        if (value == NONE || value >>> 24 != STRINGS) return NONE;
        Integer found = strings(value).after.get(text.substring(Character.charCount(first)));
        return found == null ? NONE : found;
    }

    int longestThatEnds(int order) {
        int most = 1;
        for (int[] all : expansions) if (all[all.length - 1] == order) most = Math.max(most, all.length);
        return most;
    }
}
