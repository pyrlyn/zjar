package java.util.regex;

import java.util.Arrays;

/**
 * Sets of characters. Each is the sorted places where the characters change between those outside and
 * those inside: {'a', 'c'} is a and b.
 */
final class Ranges {
    static final int END = Character.MAX_CODE_POINT + 1;
    static final int[] NONE = {};
    static final int[] ALL = {0, END};
    static final int[] DIGIT = {'0', '9' + 1};
    static final int[] WORD = {'0', '9' + 1, 'A', 'Z' + 1, '_', '_' + 1, 'a', 'z' + 1};
    static final int[] SPACE = {'\t', '\r' + 1, ' ', ' ' + 1};
    static final int[] HORIZONTAL = {'\t', '\t' + 1, ' ', ' ' + 1, 0xA0, 0xA1, 0x1680, 0x1681, 0x180E, 0x180F, 0x2000, 0x200B, 0x202F, 0x2030, 0x205F, 0x2060, 0x3000, 0x3001};
    static final int[] VERTICAL = {'\n', '\r' + 1, 0x85, 0x86, 0x2028, 0x202A};
    static final int[] LINE_ENDS = {'\n', '\n' + 1, '\r', '\r' + 1, 0x85, 0x86, 0x2028, 0x202A};

    /** Names that a pattern can have after \p, and in the same place what `has` calls each. */
    private static final String[] JAVA_NAMES = {
        "LowerCase", "UpperCase", "Alphabetic", "Ideographic", "TitleCase", "Digit", "Defined", "Letter", "LetterOrDigit", "JavaIdentifierStart",
        "JavaIdentifierPart", "UnicodeIdentifierStart", "UnicodeIdentifierPart", "IdentifierIgnorable", "SpaceChar", "Whitespace", "ISOControl", "Mirrored",
    };
    static final int LOWER = 0;
    static final int UPPER = 1;
    static final int ALPHABETIC = 2;
    static final int IDEOGRAPHIC = 3;
    static final int TITLE = 4;
    static final int ANY_DIGIT = 5;
    static final int LETTER = 7;
    static final int CONTROL = 16;
    static final int WHITE_SPACE = 18;
    static final int PUNCTUATION = 19;
    static final int HEX_DIGIT = 20;
    static final int ALPHANUMERIC = 21;
    static final int BLANK = 22;
    static final int GRAPH = 23;
    static final int PRINT = 24;
    static final int ANY_WORD = 25;
    /** From here on by the bits of the types. */
    private static final int TYPES = 26;

    /** The types by the letters of Unicode, in the order of the numbers in `Character`. */
    private static final String TYPE_NAMES = "CnLuLlLtLmLoMnMeMcNdNlNoZsZlZpCcCf__CoCsPdPsPePcPoSmScSkSoPiPf";

    /** What was made of each kind. */
    private static final int[][] made = new int[TYPES][];
    private static int[] cased;
    private static int[] madeTypes = new int[8];
    private static int[][] madeOfTypes = new int[8][];
    private static int madeCount;

    private Ranges() {
    }

    static int[] of(int from, int to) {
        return new int[] {from, to + 1};
    }

    static boolean contains(int[] set, int c) {
        int low = 0, high = set.length;
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (set[middle] <= c) low = middle + 1;
            else high = middle;
        }
        return (low & 1) != 0;
    }

    static int[] not(int[] set) {
        if (set.length != 0 && set[0] == 0) {
            if (set[set.length - 1] == END) return Arrays.copyOfRange(set, 1, set.length - 1);
            int[] rest = Arrays.copyOfRange(set, 1, set.length + 1);
            rest[rest.length - 1] = END;
            return rest;
        }
        boolean open = set.length != 0 && set[set.length - 1] == END;
        int[] rest = new int[open ? set.length : set.length + 2];
        System.arraycopy(set, 0, rest, 1, open ? set.length - 1 : set.length);
        if (!open) rest[rest.length - 1] = END;
        return rest;
    }

    static int[] or(int[] a, int[] b) {
        return merge(a, b, 1);
    }

    static int[] and(int[] a, int[] b) {
        return merge(a, b, 2);
    }

    /** What is in at least this many of the two. */
    private static int[] merge(int[] a, int[] b, int wanted) {
        int[] all = new int[a.length + b.length];
        int size = 0, i = 0, j = 0;
        while (i < a.length || j < b.length) {
            int at = i == a.length ? b[j] : j == b.length ? a[i] : Math.min(a[i], b[j]);
            boolean before = (i & 1) + (j & 1) >= wanted;
            if (i < a.length && a[i] == at) i++;
            if (j < b.length && b[j] == at) j++;
            if ((i & 1) + (j & 1) >= wanted != before) all[size++] = at;
        }
        return Arrays.copyOf(all, size);
    }

    private static boolean isType(int c, int types) {
        return (types >> Character.getType(c) & 1) != 0;
    }

    private static boolean has(int kind, int c) {
        switch (kind) {
            case LOWER: return Character.isLowerCase(c);
            case UPPER: return Character.isUpperCase(c);
            case ALPHABETIC: return Character.isAlphabetic(c);
            case IDEOGRAPHIC: return Character.isIdeographic(c);
            case TITLE: return Character.isTitleCase(c);
            case ANY_DIGIT: return Character.isDigit(c);
            case 6: return Character.isDefined(c);
            case LETTER: return Character.isLetter(c);
            case 8: return Character.isLetterOrDigit(c);
            case 9: return Character.isJavaIdentifierStart(c);
            case 10: return Character.isJavaIdentifierPart(c);
            case 11: return Character.isUnicodeIdentifierStart(c);
            case 12: return Character.isUnicodeIdentifierPart(c);
            case 13: return Character.isIdentifierIgnorable(c);
            case 14: return Character.isSpaceChar(c);
            case 15: return Character.isWhitespace(c);
            case CONTROL: return Character.isISOControl(c);
            case 17: return Character.isMirrored(c);
            case WHITE_SPACE: return isType(c, typesOf("Z")) || c >= '\t' && c <= '\r' || c == 0x85;
            case PUNCTUATION: return isType(c, typesOf("P"));
            case HEX_DIGIT: return Character.isDigit(c) || (c | 0x20) >= 'a' && (c | 0x20) <= 'f' || c >= 0xFF21 && c <= 0xFF26 || c >= 0xFF41 && c <= 0xFF46;
            case ALPHANUMERIC: return Character.isAlphabetic(c) || Character.isDigit(c);
            case BLANK: return Character.getType(c) == Character.SPACE_SEPARATOR || c == '\t';
            case GRAPH: return !isType(c, typesOf("Z") | typesOf("Cc") | typesOf("Cs") | typesOf("Cn"));
            case PRINT: return (has(GRAPH, c) || has(BLANK, c)) && !has(CONTROL, c);
            case ANY_WORD: return Character.isAlphabetic(c) || isType(c, typesOf("M") | typesOf("Nd") | typesOf("Pc")) || c == 0x200C || c == 0x200D;
            default: throw new AssertionError();
        }
    }

    /** All characters of a kind. */
    static int[] all(int kind) {
        if (made[kind] == null) made[kind] = found(kind, 0);
        return made[kind];
    }

    /** Those with one of the types. It keeps them, as `all` does. */
    private static int[] ofTypes(int types) {
        int i = 0;
        for (; i < madeCount; i++) if (madeTypes[i] == types) return madeOfTypes[i];
        if (i == madeTypes.length) {
            madeTypes = Arrays.copyOf(madeTypes, 2 * i);
            madeOfTypes = Arrays.copyOf(madeOfTypes, 2 * i);
        }
        madeTypes[i] = types;
        madeOfTypes[i] = found(TYPES, types);
        return madeOfTypes[madeCount++];
    }

    private static int[] found(int kind, int types) {
        int[] all = new int[64];
        int size = 0;
        for (int c = 0; c < END; c = next(c)) {
            boolean in = kind == TYPES ? isType(c, types) : has(kind, c);
            if (in == ((size & 1) != 0)) continue;
            if (size == all.length) all = Arrays.copyOf(all, 2 * size);
            all[size++] = c;
        }
        if ((size & 1) != 0) {
            all = Arrays.copyOf(all, size + 1);
            all[size++] = END;
        }
        return Arrays.copyOf(all, size);
    }

    /** The next character that can be of another kind: Unicode 13 has long runs without a letter. */
    private static int next(int c) {
        switch (c) {
            case 0x32000: return 0xE0000;
            case 0xE1000: return 0xF0000;
            case 0xF0000: return 0xFFFFE;
            case 0x100000: return 0x10FFFE;
            default: return c + 1;
        }
    }

    /** The bits of a type or of all with this first letter, or 0. */
    private static int typesOf(String name) {
        int types = 0;
        for (int i = 0; i < TYPE_NAMES.length(); i += 2) {
            if (name.length() <= 2 && TYPE_NAMES.startsWith(name, i) && name.charAt(0) != '_') types |= 1 << i / 2;
        }
        return types;
    }

    /** Those that Unicode calls so, or null. */
    static int[] ofType(String name) {
        if (name.equals("LC")) return ofTypes(typesOf("Lu") | typesOf("Ll") | typesOf("Lt"));
        if (name.equals("LD")) return all(8);
        if (name.equals("L1")) return of(0, 0xFF);
        if (name.equals("all")) return ALL;
        int types = name.isEmpty() ? 0 : typesOf(name);
        return types == 0 ? null : ofTypes(types);
    }

    /** The ASCII characters that POSIX calls so, or null. */
    static int[] ofPosix(String name) {
        switch (name) {
            case "ASCII": return of(0, 0x7F);
            case "Alnum": return new int[] {'0', '9' + 1, 'A', 'Z' + 1, 'a', 'z' + 1};
            case "Alpha": return new int[] {'A', 'Z' + 1, 'a', 'z' + 1};
            case "Blank": return new int[] {'\t', '\t' + 1, ' ', ' ' + 1};
            case "Cntrl": return new int[] {0, 0x20, 0x7F, 0x80};
            case "Digit": return DIGIT;
            case "Graph": return of('!', '~');
            case "Lower": return of('a', 'z');
            case "Print": return of(' ', '~');
            case "Punct": return new int[] {'!', '/' + 1, ':', '@' + 1, '[', '`' + 1, '{', '~' + 1};
            case "Space": return SPACE;
            case "Upper": return of('A', 'Z');
            case "XDigit": return new int[] {'0', '9' + 1, 'A', 'F' + 1, 'a', 'f' + 1};
            default: return null;
        }
    }

    /** Those for which `Character` has a method `is` and this name, or null. */
    static int[] ofJava(String name) {
        for (int i = 0; i < JAVA_NAMES.length; i++) if (JAVA_NAMES[i].equals(name)) return all(i);
        return null;
    }

    /** Those with this property of Unicode, in capital letters, or null. */
    static int[] ofProperty(String name) {
        switch (name) {
            case "ALPHABETIC": return all(ALPHABETIC);
            case "LETTER": return all(LETTER);
            case "IDEOGRAPHIC": return all(IDEOGRAPHIC);
            case "LOWERCASE": return all(LOWER);
            case "UPPERCASE": return all(UPPER);
            case "TITLECASE": return all(TITLE);
            case "WHITE_SPACE":
            case "WHITESPACE": return all(WHITE_SPACE);
            case "CONTROL": return all(CONTROL);
            case "PUNCTUATION": return all(PUNCTUATION);
            case "HEX_DIGIT":
            case "HEXDIGIT": return all(HEX_DIGIT);
            case "ASSIGNED": return not(ofType("Cn"));
            case "NONCHARACTER_CODE_POINT":
            case "NONCHARACTERCODEPOINT": return nonCharacters();
            case "DIGIT": return all(ANY_DIGIT);
            case "ALNUM": return all(ALPHANUMERIC);
            case "BLANK": return all(BLANK);
            case "GRAPH": return all(GRAPH);
            case "PRINT": return all(PRINT);
            case "WORD": return all(ANY_WORD);
            case "JOIN_CONTROL":
            case "JOINCONTROL": return of(0x200C, 0x200D);
            default: return null;
        }
    }

    /** Those that POSIX calls so, with all characters of Unicode, or null. */
    static int[] ofUnicodePosix(String name) {
        switch (name.toUpperCase()) {
            case "ALPHA": return all(ALPHABETIC);
            case "LOWER": return all(LOWER);
            case "UPPER": return all(UPPER);
            case "SPACE": return all(WHITE_SPACE);
            case "PUNCT": return all(PUNCTUATION);
            case "XDIGIT": return all(HEX_DIGIT);
            case "ALNUM": return all(ALPHANUMERIC);
            case "CNTRL": return all(CONTROL);
            case "DIGIT": return all(ANY_DIGIT);
            case "BLANK": return all(BLANK);
            case "GRAPH": return all(GRAPH);
            case "PRINT": return all(PRINT);
            default: return null;
        }
    }

    private static int[] nonCharacters() {
        int[] all = new int[36];
        all[0] = 0xFDD0;
        all[1] = 0xFDF0;
        for (int i = 0; i < 17; i++) {
            all[2 * i + 2] = (i << 16) + 0xFFFE;
            all[2 * i + 3] = (i + 1) << 16;
        }
        return all;
    }

    /** What stands for all cases of a character. */
    static int folded(int c) {
        return Character.toLowerCase(Character.toUpperCase(c));
    }

    /** The characters with several cases, all below U+20000. */
    private static int[] cased() {
        if (cased != null) return cased;
        int[] all = new int[4096];
        int size = 0;
        for (int c = 0; c < 0x20000; c++) {
            if (Character.toUpperCase(c) != c || folded(c) != c) all[size++] = c;
        }
        cased = Arrays.copyOf(all, size);
        return cased;
    }

    /** With the other cases of a character. */
    static int[] single(int c, boolean unicode) {
        int[] set = of(c, c);
        if (!unicode) return c < 0x80 && Character.isLetter(c) ? or(set, of(c ^ 0x20, c ^ 0x20)) : set;
        // Java looks for others only when this one has two cases, so a sharp s does not stand for the capital one.
        if (Character.toUpperCase(c) == Character.toLowerCase(Character.toUpperCase(c))) return set;
        int same = folded(c);
        set = or(set, of(same, same));
        for (int other : cased()) if (folded(other) == same) set = or(set, of(other, other));
        return set;
    }

    /** With the characters that have a case in the range. */
    static int[] range(int from, int to, boolean unicode) {
        int[] set = of(from, to);
        if (!unicode) {
            for (int c = 'a'; c <= 'z'; c++) {
                boolean lower = c >= from && c <= to, upper = c - 0x20 >= from && c - 0x20 <= to;
                if (lower != upper) set = or(set, of(lower ? c - 0x20 : c, lower ? c - 0x20 : c));
            }
            return set;
        }
        int[] more = new int[2 * cased().length];
        int size = 0;
        for (int c : cased()) {
            int upper = Character.toUpperCase(c), lower = folded(c);
            if ((upper < from || upper > to) && (lower < from || lower > to)) continue;
            if (size != 0 && more[size - 1] == c) size--;
            else more[size++] = c;
            more[size++] = c + 1;
        }
        return or(set, Arrays.copyOf(more, size));
    }
}
