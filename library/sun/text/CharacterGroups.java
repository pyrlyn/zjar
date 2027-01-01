package sun.text;

import java.util.Arrays;
import java.util.Locale;

/** The scripts and blocks of the characters. */
public final class CharacterGroups {
    /** The first character of each run. */
    private static final class Starts {
        static final int[] SCRIPTS = starts(GroupTable.SCRIPTS);
        static final int[] BLOCKS = starts(GroupTable.BLOCKS);
        static final int[] GRAPHEMES = starts(GroupTable.GRAPHEMES);
    }

    private CharacterGroups() {}

    /** The characters of a script, or null when there is none with this name. */
    public static int[] script(String name) {
        return characters(GroupTable.SCRIPTS, scriptNumber(name.toUpperCase()));
    }

    /** The characters of a block, or null when there is none with this name. */
    public static int[] block(String name) {
        return characters(GroupTable.BLOCKS, blockNumber(name.toUpperCase()));
    }

    /** The number of the script with this name or code, or -1. */
    public static int scriptNumber(String name) {
        return number(GroupTable.SCRIPT_NAMES, name);
    }

    /** The number of the block with this name, or -1. */
    public static int blockNumber(String name) {
        return number(GroupTable.BLOCK_NAMES, name);
    }

    public static int scriptOf(int c) {
        return at(GroupTable.SCRIPTS, Starts.SCRIPTS, c);
    }

    /** 0 is for no block. */
    public static int blockOf(int c) {
        return at(GroupTable.BLOCKS, Starts.BLOCKS, c);
    }

    /** What a character can be in a grapheme: scripts/PatternTables.java finds them in this order. */
    private static final int OTHER = 0, CONTROL = 1, MARK = 2, JOINER = 3, PREFIX = 4, FLAG = 5, PICTURE = 6, FIRST = 7, VOWEL = 8, LAST = 9, SYLLABLE = 10;

    /** The end of the grapheme that begins here. What is at `end` or after it does not count. */
    public static int graphemeEnd(CharSequence text, int at, int end) {
        int c = Character.codePointAt(text, at), kind = graphemeKind(c);
        at += Character.charCount(c);
        // Whether another part of a picture can follow a joiner, and the other half of a flag.
        boolean picture = kind == PICTURE, flag = kind == FLAG;
        while (at < end) {
            int next = Character.codePointAt(text, at), nextKind = graphemeKind(next);
            boolean goes;
            if (kind == CONTROL) goes = c == '\r' && next == '\n';
            else if (nextKind == CONTROL) goes = false;
            else if (nextKind == MARK || nextKind == JOINER || kind == PREFIX) goes = true;
            else if (kind == JOINER) goes = picture && nextKind == PICTURE;
            else if (kind == FLAG) goes = flag && nextKind == FLAG;
            else if (kind == FIRST) goes = nextKind == FIRST || nextKind == VOWEL || nextKind == SYLLABLE;
            else if (kind == VOWEL || kind == SYLLABLE && (c - 0xAC00) % 28 == 0) goes = nextKind == VOWEL || nextKind == LAST;
            else goes = (kind == LAST || kind == SYLLABLE) && nextKind == LAST;
            if (!goes) break;
            flag = kind == PREFIX && nextKind == FLAG;
            if (nextKind != MARK && nextKind != JOINER && nextKind != PICTURE) picture = false;
            at += Character.charCount(next);
            c = next;
            kind = nextKind;
        }
        return at;
    }

    private static int graphemeKind(int c) {
        return at(GroupTable.GRAPHEMES, Starts.GRAPHEMES, c);
    }

    /** The names of the constants in Java. The first one is empty. */
    public static String[] blocks() {
        String[] all = GroupTable.BLOCK_NAMES.split(";");
        for (int i = 0; i < all.length; i++) all[i] = constant(all[i].split("=")[0]);
        return all;
    }

    private static String constant(String name) {
        return name.replace(' ', '_').replace('-', '_');
    }

    private static int number(String names, String name) {
        if (name.isEmpty()) return -1;
        int number = 0;
        for (String all : names.split(";")) {
            String[] each = all.split("=");
            boolean found = name.equals(constant(each[0]));
            for (String one : each) found |= name.equals(one) || name.equals(one.replace(" ", ""));
            if (found) return number;
            number++;
        }
        return -1;
    }

    private static int[] characters(String runs, int number) {
        if (number < 0) return null;
        int[] all = new int[runs.length()];
        int size = 0, c = 0;
        for (int i = 0; i < runs.length(); i += 2) {
            int next = c + length(runs, i);
            if (runs.charAt(i) >> 5 == number) {
                all[size++] = c;
                all[size++] = next;
            }
            c = next;
        }
        return Arrays.copyOf(all, size);
    }

    private static int length(String runs, int i) {
        return ((runs.charAt(i) & 31) << 16) + runs.charAt(i + 1);
    }

    private static int[] starts(String runs) {
        int[] all = new int[runs.length() / 2];
        for (int i = 1; i < all.length; i++) all[i] = all[i - 1] + length(runs, 2 * i - 2);
        return all;
    }

    static void check(int c) {
        if (Character.isValidCodePoint(c)) return;
        throw new IllegalArgumentException("Not a valid Unicode code point: 0x" + Integer.toHexString(c).toUpperCase(Locale.ROOT));
    }

    private static int at(String runs, int[] starts, int c) {
        check(c);
        int found = Arrays.binarySearch(starts, c);
        return runs.charAt(2 * (found < 0 ? -found - 2 : found)) >> 5;
    }
}
