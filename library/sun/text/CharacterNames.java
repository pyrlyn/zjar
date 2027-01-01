package sun.text;

import java.util.Locale;

/** The names of the characters. The table has those that are not made of the block and the number. */
public final class CharacterNames {
    private static final String NAMES = String.join("", NameTable.NAMES), WORDS = String.join("", NameTable.WORDS);
    /** The number of digits, how many numbers have two of them, and after how many names one begins that needs no other. */
    private static final int DIGITS = 91, SHORT = 46, STEP = 64;
    /** The first character of each run with its length, and where each word and each part of NAMES begins. */
    private static final int[] RUNS = runs(), WORD_STARTS = words(), PARTS = parts();

    private CharacterNames() {}

    private static int[] runs() {
        String[] numbers = String.join("", NameTable.RUNS).split(" ");
        int[] all = new int[numbers.length];
        int c = 0;
        for (int i = 0; i < all.length; i += 2) {
            all[i] = c + Integer.parseInt(numbers[i], 36);
            all[i + 1] = Integer.parseInt(numbers[i + 1], 36);
            c = all[i] + all[i + 1];
        }
        return all;
    }

    private static int[] words() {
        int count = 2;
        for (int i = 0; i < WORDS.length(); i++) if (WORDS.charAt(i) == ' ') count++;
        int[] all = new int[count];
        int size = 1;
        for (int i = 0; i < WORDS.length(); i++) if (WORDS.charAt(i) == ' ') all[size++] = i + 1;
        all[size] = WORDS.length() + 1;
        return all;
    }

    private static int[] parts() {
        int count = 0;
        for (int i = 1; i < RUNS.length; i += 2) count += RUNS[i];
        int[] all = new int[(count + STEP - 1) / STEP];
        int at = 0;
        for (int i = 0; i < count; i++) {
            if (i % STEP == 0) all[i / STEP] = at;
            at = next(at);
        }
        return all;
    }

    private static int digit(int at) {
        char c = NAMES.charAt(at);
        return c - (c > '\\' ? '$' : '#');
    }

    private static int next(int at) {
        int words = digit(at + 1);
        at += 2;
        for (int i = 0; i < words; i++) at += digit(at) < SHORT ? 2 : 3;
        return at;
    }

    /** Puts the name that begins at a place after the words that it has from the one before. Returns where the next one begins. */
    private static int read(int at, StringBuilder name) {
        int same = digit(at), words = digit(at + 1), end = 0;
        for (int i = 0; i < same; i++) end = name.indexOf(" ", end) + 1;
        name.setLength(end);
        at += 2;
        for (int i = 0; i < words; i++) {
            int number = digit(at++);
            if (number >= SHORT) number = SHORT + (number - SHORT) * DIGITS + digit(at++);
            number = number * DIGITS + digit(at++);
            name.append(WORDS, WORD_STARTS[number], WORD_STARTS[number + 1] - 1).append(' ');
        }
        return at;
    }

    /** From words with a space after each. Those after a hyphen begin with it. */
    private static String finished(StringBuilder words, int c) {
        String name = words.substring(0, words.length() - 1).replace(" -", "-");
        return name.endsWith("#") ? name.substring(0, name.length() - 1) + number(c) : name;
    }

    private static String number(int c) {
        return Integer.toHexString(c).toUpperCase(Locale.ROOT);
    }

    /** `Character.getName`. Null for a character that Unicode does not have. */
    public static String name(int c) {
        CharacterGroups.check(c);
        int before = 0;
        for (int i = 0; i < RUNS.length && RUNS[i] <= c; i += 2) {
            if (c >= RUNS[i] + RUNS[i + 1]) {
                before += RUNS[i + 1];
                continue;
            }
            before += c - RUNS[i];
            StringBuilder name = new StringBuilder();
            int at = PARTS[before / STEP];
            for (int k = before - before % STEP; k <= before; k++) at = read(at, name);
            return finished(name, c);
        }
        if (Character.getType(c) == Character.UNASSIGNED) return null;
        return CharacterGroups.blocks()[CharacterGroups.blockOf(c)].replace('_', ' ') + " " + number(c);
    }

    /** `Character.codePointOf`. */
    public static int codePointOf(String name) {
        String wanted = name.trim().toUpperCase(Locale.ROOT);
        int c = find(wanted);
        if (c < 0) throw new IllegalArgumentException("Unrecognized character name :" + wanted);
        return c;
    }

    /** -1 when there is no such name. */
    public static int find(String any) {
        String wanted = any.trim().toUpperCase(Locale.ROOT);
        if (wanted.isEmpty()) return -1;
        StringBuilder name = new StringBuilder();
        int at = 0;
        for (int i = 0; i < RUNS.length; i += 2) {
            for (int c = RUNS[i]; c < RUNS[i] + RUNS[i + 1]; c++) {
                at = read(at, name);
                if (name.charAt(0) == wanted.charAt(0) && finished(name, c).equals(wanted)) return c;
            }
        }
        try {
            int c = Integer.parseInt(wanted.substring(wanted.lastIndexOf(' ') + 1), 16);
            if (Character.isValidCodePoint(c) && wanted.equals(name(c))) return c;
        } catch (NumberFormatException e) {
            // Then it is no number.
        }
        return -1;
    }
}
