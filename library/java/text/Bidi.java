package java.text;

import java.util.Arrays;

import sun.util.resources.Texts;

/**
 * The levels of a text whose parts are read from left to right and from right to left, as in Unicode
 * Standard Annex 9. An even level goes from left to right, an odd one from right to left.
 *
 * <p>Where the answers of Java 17 leave the standard, this class does what Java does.
 */
public final class Bidi {
    public static final int DIRECTION_LEFT_TO_RIGHT = 0;
    public static final int DIRECTION_RIGHT_TO_LEFT = 1;
    public static final int DIRECTION_DEFAULT_LEFT_TO_RIGHT = -2;
    public static final int DIRECTION_DEFAULT_RIGHT_TO_LEFT = -1;

    private static final byte L = Character.DIRECTIONALITY_LEFT_TO_RIGHT;
    private static final byte R = Character.DIRECTIONALITY_RIGHT_TO_LEFT;
    private static final byte AL = Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC;
    private static final byte EN = Character.DIRECTIONALITY_EUROPEAN_NUMBER;
    private static final byte ES = Character.DIRECTIONALITY_EUROPEAN_NUMBER_SEPARATOR;
    private static final byte ET = Character.DIRECTIONALITY_EUROPEAN_NUMBER_TERMINATOR;
    private static final byte AN = Character.DIRECTIONALITY_ARABIC_NUMBER;
    private static final byte CS = Character.DIRECTIONALITY_COMMON_NUMBER_SEPARATOR;
    private static final byte NSM = Character.DIRECTIONALITY_NONSPACING_MARK;
    private static final byte BN = Character.DIRECTIONALITY_BOUNDARY_NEUTRAL;
    private static final byte B = Character.DIRECTIONALITY_PARAGRAPH_SEPARATOR;
    private static final byte S = Character.DIRECTIONALITY_SEGMENT_SEPARATOR;
    private static final byte WS = Character.DIRECTIONALITY_WHITESPACE;
    private static final byte ON = Character.DIRECTIONALITY_OTHER_NEUTRALS;
    private static final byte LRE = Character.DIRECTIONALITY_LEFT_TO_RIGHT_EMBEDDING;
    private static final byte LRO = Character.DIRECTIONALITY_LEFT_TO_RIGHT_OVERRIDE;
    private static final byte RLE = Character.DIRECTIONALITY_RIGHT_TO_LEFT_EMBEDDING;
    private static final byte RLO = Character.DIRECTIONALITY_RIGHT_TO_LEFT_OVERRIDE;
    private static final byte PDF = Character.DIRECTIONALITY_POP_DIRECTIONAL_FORMAT;
    private static final byte LRI = Character.DIRECTIONALITY_LEFT_TO_RIGHT_ISOLATE;
    private static final byte RLI = Character.DIRECTIONALITY_RIGHT_TO_LEFT_ISOLATE;
    private static final byte FSI = Character.DIRECTIONALITY_FIRST_STRONG_ISOLATE;
    private static final byte PDI = Character.DIRECTIONALITY_POP_DIRECTIONAL_ISOLATE;
    private static final int DEEPEST = 125;

    /** The value of {@link #direction} for a text with parts in both directions. */
    private static final int MIXED = 2;
    /** Each bracket that opens, and the one that closes it. */
    private static final String PAIRS = "()[]{}\u0f3a\u0f3b\u0f3c\u0f3d\u169b\u169c\u2045\u2046\u207d\u207e"
            + "\u208d\u208e\u2308\u2309\u230a\u230b\u2329\u232a\u2768\u2769\u276a\u276b\u276c\u276d\u276e\u276f"
            + "\u2770\u2771\u2772\u2773\u2774\u2775\u27c5\u27c6\u27e6\u27e7\u27e8\u27e9\u27ea\u27eb\u27ec\u27ed"
            + "\u27ee\u27ef\u2983\u2984\u2985\u2986\u2987\u2988\u2989\u298a\u298b\u298c\u298d\u2990\u298f\u298e"
            + "\u2991\u2992\u2993\u2994\u2995\u2996\u2997\u2998\u29d8\u29d9\u29da\u29db\u29fc\u29fd\u2e22\u2e23"
            + "\u2e24\u2e25\u2e26\u2e27\u2e28\u2e29\u3008\u3009\u300a\u300b\u300c\u300d\u300e\u300f\u3010\u3011"
            + "\u3014\u3015\u3016\u3017\u3018\u3019\u301a\u301b\ufe59\ufe5a\ufe5b\ufe5c\ufe5d\ufe5e\uff08\uff09"
            + "\uff3b\uff3d\uff5b\uff5d\uff5f\uff60\uff62\uff63";

    private final char[] text;
    /** The class of each character, and BN for the second half of a pair. */
    private final byte[] classes;
    private byte[] levels;
    /** The levels that {@link #toString} has: in one direction, the ones before the rules for classes, if any. */
    private byte[] shown;
    /** The level of the paragraph of each character. */
    private final byte[] bases;
    /** The level of the first paragraph. */
    private int base;
    /** 0 or 1 if all goes from left to right or from right to left, or {@link #MIXED}. */
    private int direction;
    /** Where each run begins, and the end of the last one. */
    private int[] starts;

    // What the text has, while its direction is not known yet.
    private boolean isLeft;
    private boolean isRight;
    private boolean isNumber;
    private boolean isBetween;
    private boolean isExplicit;
    private final boolean isLine;
    /** Whether {@link #shown} has a bracket whose direction is overridden: Java's level of it is not known. */
    private boolean isBracket;
    /** Whether a line has a level below its own: Java's levels of its runs are not known. */
    private boolean isLower;
    private int previous;

    public Bidi(String paragraph, int flags) {
        this(charsOf(paragraph), null, flags);
    }

    /** The attributes that say something about directions belong to java.desktop, which zjar does not have. */
    public Bidi(AttributedCharacterIterator paragraph) {
        this(charsOf(paragraph), null, DIRECTION_DEFAULT_LEFT_TO_RIGHT);
    }

    public Bidi(char[] text, int textStart, byte[] embeddings, int embStart, int paragraphLength, int flags) {
        this(part(text, textStart, paragraphLength, embeddings, embStart),
                embeddings == null ? null : Arrays.copyOfRange(embeddings, embStart, embStart + paragraphLength), flags);
    }

    private static char[] charsOf(String paragraph) {
        if (paragraph == null) throw new IllegalArgumentException("paragraph is null");
        return paragraph.toCharArray();
    }

    private static char[] charsOf(AttributedCharacterIterator paragraph) {
        if (paragraph == null) throw new IllegalArgumentException("paragraph is null");
        StringBuilder chars = new StringBuilder();
        for (char c = paragraph.first(); c != CharacterIterator.DONE; c = paragraph.next()) chars.append(c);
        return chars.toString().toCharArray();
    }

    private static char[] part(char[] text, int start, int length, byte[] embeddings, int embStart) {
        if (text == null) throw new IllegalArgumentException("text is null");
        if (length < 0) throw new IllegalArgumentException("bad length: " + length);
        if (start < 0 || length > text.length - start) {
            throw new IllegalArgumentException("bad range: " + start + " length: " + length + " for text of length: " + text.length);
        }
        if (embeddings != null && (embStart < 0 || length > embeddings.length - embStart)) {
            // Java names the length of the text here, too.
            throw new IllegalArgumentException(
                    "bad range: " + embStart + " length: " + length + " for embeddings of length: " + text.length);
        }
        return Arrays.copyOfRange(text, start, start + length);
    }

    private Bidi(char[] text, byte[] given, int flags) {
        int length = text.length;
        this.text = text;
        isLine = false;
        classes = new byte[length];
        levels = new byte[length];
        shown = new byte[length];
        bases = new byte[length];
        for (int i = 0; i < length; i++) {
            int c = Character.codePointAt(text, i);
            classes[i] = classOf(c);
            if (c > 0xFFFF) {
                // The two halves of a pair have one level, the one of the second.
                classes[i + 1] = classes[i];
                classes[i++] = BN;
            }
        }
        isExplicit = given != null;
        for (byte of : classes) isExplicit |= isInitiator(of) || of == PDI || of != BN && isRemoved(of);
        if (given != null) check(given);
        int otherwise = flags == DIRECTION_RIGHT_TO_LEFT || flags == DIRECTION_DEFAULT_RIGHT_TO_LEFT ? 1 : 0;
        boolean isDefault = flags == DIRECTION_DEFAULT_RIGHT_TO_LEFT || flags == DIRECTION_DEFAULT_LEFT_TO_RIGHT;
        base = otherwise;
        int last = -1;
        for (int at = 0; at < length;) {
            int end = at;
            while (end < length && classes[end] != B) end++;
            if (end < length) end += text[end] == '\r' && end + 1 < length && text[end + 1] == '\n' ? 2 : 1;
            int level = isDefault ? strong(at, end, otherwise) : otherwise;
            if (at == 0) {
                base = level;
                if (level == 0) isLeft = true;
                else isRight = true;
            }
            previous = level;
            paragraph(at, end, level, last < 0 ? level : last, given, otherwise);
            last = level;
            Arrays.fill(bases, at, end, (byte) level);
            at = end;
        }
        direction = MIXED;
        boolean isPlain = length == 0 || given == null && isOne();
        if (isPlain || isExplicit && isOne(isLeft, isRight, isNumber, isBetween)) {
            levels = bases;
            direction = base;
            if (isPlain) {
                Arrays.fill(shown, (byte) 0);
                isBracket = false;
            }
        } else {
            shown = levels;
            isBracket = false;
        }
        starts = runs();
    }

    /**
     * What Java answers for embeddings together with characters that have no level of their own, or with more
     * than one paragraph, follows no rule that is known.
     */
    private void check(byte[] given) {
        int length = text.length;
        for (int i = 0; i < length; i++) {
            byte of = classes[i];
            boolean isPair = i + 1 < length && Character.isSurrogatePair(text[i], text[i + 1]) && given[i] == given[i + 1];
            if (isRemoved(of) && !isPair || isInitiator(of) || of == PDI || of == B && i + 1 < length) {
                Texts.stop("embeddings in a Bidi for a text with control characters or several paragraphs");
            }
        }
    }

    /** The line from one place to another: spaces at its end have the level of the paragraph. */
    private Bidi(Bidi whole, int from, int to) {
        isLine = true;
        text = Arrays.copyOfRange(whole.text, from, to);
        levels = Arrays.copyOfRange(whole.levels, from, to);
        classes = Arrays.copyOfRange(whole.classes, from, to);
        bases = Arrays.copyOfRange(whole.bases, from, to);
        base = bases[0];
        direction = whole.direction;
        int length = to - from;
        if (direction == MIXED) {
            for (int i = length - 1; i >= 0 && classes[length - 1] != B; i--) {
                byte of = classes[i];
                if (of != WS && of != B && of != S && !isInitiator(of) && of != PDI && !isRemoved(of)) break;
                levels[i] = (byte) base;
            }
            int is = levels[0] & 1;
            for (byte level : levels) {
                if ((level & 1) != is) is = MIXED;
                isLower |= level < base;
            }
            direction = is;
            if (is != MIXED) base = is == 0 ? base + 1 & ~1 : base | 1;
        }
        shown = Arrays.copyOfRange(whole.shown, from, to);
        isBracket = whole.isBracket;
        if (direction != MIXED) {
            Arrays.fill(levels, (byte) base);
            isLower = false;
        }
        starts = runs();
    }

    private int[] runs() {
        int length = levels.length;
        int count = length == 0 ? 0 : 1;
        for (int i = 1; i < length; i++) if (levels[i] != levels[i - 1]) count++;
        if (direction != MIXED && count > 1) count = 1;
        int[] places = new int[count + 1];
        places[count] = length;
        int run = 1;
        for (int i = 1; i < length && run < count; i++) if (levels[i] != levels[i - 1]) places[run++] = i;
        return places;
    }

    public Bidi createLineBidi(int lineStart, int lineLimit) {
        if (isLine) throw new IllegalStateException();
        inRange(lineStart, lineLimit);
        inRange(lineLimit, text.length + 1);
        return new Bidi(this, lineStart, lineLimit);
    }

    private static void inRange(int value, int end) {
        if (value < 0 || value >= end) throw new IllegalArgumentException("Value " + value + " is out of range 0 to " + end);
    }

    public boolean isMixed() {
        return !isLeftToRight() && !isRightToLeft();
    }

    public boolean isLeftToRight() {
        return direction == 0 && (base & 1) == 0;
    }

    public boolean isRightToLeft() {
        return direction == 1 && (base & 1) == 1;
    }

    public int getLength() {
        return text.length;
    }

    public boolean baseIsLeftToRight() {
        return base == 0;
    }

    public int getBaseLevel() {
        return base;
    }

    public int getLevelAt(int offset) {
        return offset < 0 || offset >= text.length ? base : levels[offset];
    }

    public int getRunCount() {
        return starts.length - 1;
    }

    public int getRunLevel(int run) {
        if (run < 0 || run >= starts.length - 1) return base;
        if (isLower) Texts.stop("the level of a run in a line of several paragraphs");
        return levels[starts[run]];
    }

    public int getRunStart(int run) {
        if (starts.length == 2) return 0;
        return run == starts.length - 1 ? text.length : starts[at(run)];
    }

    public int getRunLimit(int run) {
        return starts.length == 2 ? text.length : starts[at(run) + 1];
    }

    private int at(int run) {
        int count = starts.length - 1;
        if (run >= 0 && run < count) return run;
        throw new ArrayIndexOutOfBoundsException("Index " + run + " out of bounds for length " + count);
    }

    public static boolean requiresBidi(char[] text, int start, int limit) {
        if (start < 0 || start > limit || limit > text.length) {
            throw new IllegalArgumentException("Value start " + start + " is out of range 0 to " + limit
                    + ", or limit " + limit + " is beyond the text length " + text.length);
        }
        for (int i = start; i < limit; i++) {
            switch (classOf(text[i])) {
                case R, AL, AN, RLE, RLO -> {
                    return true;
                }
                default -> {}
            }
        }
        return false;
    }

    public static void reorderVisually(byte[] levels, int levelStart, Object[] objects, int objectStart, int count) {
        if (levelStart < 0 || levels.length <= levelStart) {
            throw new IllegalArgumentException("Value levelStart " + levelStart + " is out of range 0 to " + (levels.length - 1));
        }
        if (objectStart < 0 || objects.length <= objectStart) {
            throw new IllegalArgumentException("Value objectStart " + objectStart + " is out of range 0 to " + (objects.length - 1));
        }
        if (count < 0 || objects.length < objectStart + count) {
            throw new IllegalArgumentException("Value count " + count
                    + " is less than zero, or objectStart + count is beyond objects length " + objects.length);
        }
        byte[] of = new byte[count];
        System.arraycopy(levels, levelStart, of, 0, count);
        int highest = 0;
        int odd = Integer.MAX_VALUE;
        for (byte level : of) {
            if (level < 0 || level > DEEPEST + 1) {
                throw new NullPointerException("Cannot load from int array because \"indexMap\" is null");
            }
            highest = Math.max(highest, level);
            if ((level & 1) != 0) odd = Math.min(odd, level);
        }
        for (int level = highest; level >= odd; level--) {
            for (int i = 0; i < count; i++) {
                if (of[i] < level) continue;
                int end = i;
                while (end < count && of[end] >= level) end++;
                for (int a = objectStart + i, b = objectStart + end - 1; a < b; a++, b--) {
                    Object one = objects[a];
                    objects[a] = objects[b];
                    objects[b] = one;
                }
                i = end;
            }
        }
    }

    public String toString() {
        if (text.length == 0) throw new ArrayIndexOutOfBoundsException("Index 0 out of bounds for length 0");
        if (isBracket) Texts.stop("Bidi.toString for a bracket whose direction is overridden");
        StringBuilder all = new StringBuilder("jdk.internal.icu.text.BidiBase[dir: ").append(direction)
                .append(" baselevel: ").append(base).append(" length: ").append(text.length).append(" runs: [");
        for (int i = 0; i < text.length; i++) all.append(i == 0 ? "" : " ").append(shown[i]);
        all.append("] text: [");
        for (int i = 0; i < text.length; i++) all.append(i == 0 ? "" : " ").append("0x").append(Integer.toHexString(text[i]));
        return all.append("]]").toString();
    }

    private static boolean isOne(boolean isLeft, boolean isRight, boolean isNumber, boolean isBetween) {
        return !isRight && !(isNumber && isBetween) || !isLeft && !isNumber;
    }

    /** Whether the classes alone show that the text has one direction. */
    private boolean isOne() {
        boolean isLeft = false;
        boolean isRight = false;
        boolean isNumber = false;
        boolean isBetween = false;
        for (int i = 0; i < text.length; i++) {
            if (bases[i] == 0) isLeft = true;
            else isRight = true;
            isBetween |= isNeutral(classes[i]) || isRemoved(classes[i]) || classes[i] == ES || classes[i] == ET || classes[i] == CS;
            switch (classes[i]) {
                case L, EN, LRE, LRO, LRI -> isLeft = true;
                case R, AL, RLE, RLO, RLI -> isRight = true;
                case AN -> isNumber = true;
                case FSI -> {
                    int end = i;
                    int depth = 0;
                    for (; end < text.length; end++) {
                        byte of = classes[end];
                        if (of == B) break;
                        if (of == LRI || of == RLI || of == FSI) depth++;
                        if (of == PDI && --depth == 0) break;
                    }
                    int is = strong(i + 1, end, -1);
                    int rest = end + 1 < text.length && text[end] == '\r' && text[end + 1] == '\n' ? 2 : 1;
                    if (is == 1) isRight = true;
                    else if (is == 0 || end + rest >= text.length || classes[end] == PDI) isLeft = true;
                }
                default -> {}
            }
        }
        return isOne(isLeft, isRight, isNumber, isBetween);
    }

    /** The class of a character, also of one that Unicode does not define yet. */
    private static byte classOf(int c) {
        byte of = Character.getDirectionality(c);
        if (of != Character.DIRECTIONALITY_UNDEFINED) return of;
        if ((c & 0xFFFE) == 0xFFFE || isIn(c, "\u2065\u2065\ufdd0\ufdef\ufff0\ufff8") || c >= 0xE0000 && c < 0xE1000) return BN;
        if (isIn(c, "\u20c0\u20cf")) return ET;
        if (isIn(c, "\u0600\u07bf\u0860\u086f\u08a0\u08ff\ufb50\ufdff\ufe70\ufeff")) return AL;
        if (isIn(c, "\u0590\u05ff\u07c0\u085f\u0870\u089f\ufb1d\ufb4f")) return R;
        if (c >= 0x10800 && c < 0x11000) return c >= 0x10D00 && c < 0x10D40 || c >= 0x10F30 && c < 0x10F70 ? AL : R;
        if (c >= 0x1E800 && c < 0x1F000) {
            return c >= 0x1EC70 && c < 0x1ECC0 || c >= 0x1ED00 && c < 0x1ED50 || c >= 0x1EE00 && c < 0x1EF00 ? AL : R;
        }
        return L;
    }

    private static boolean isIn(int c, String ranges) {
        for (int i = 0; i < ranges.length(); i += 2) if (c >= ranges.charAt(i) && c <= ranges.charAt(i + 1)) return true;
        return false;
    }

    /** The level of the first strong character, which is not within an isolate. */
    private int strong(int at, int end, int otherwise) {
        int depth = 0;
        for (int i = at; i < end; i++) {
            switch (classes[i]) {
                case LRI, RLI, FSI -> depth++;
                case PDI -> {
                    if (depth > 0) depth--;
                }
                case L -> {
                    if (depth == 0) return 0;
                }
                case R, AL -> {
                    if (depth == 0) return 1;
                }
                default -> {}
            }
        }
        return otherwise;
    }

    /** The end of the isolate that begins at a place, or the end of the paragraph. */
    private int close(int at, int end) {
        int depth = 1;
        for (int i = at + 1; i < end; i++) {
            if (classes[i] == LRI || classes[i] == RLI || classes[i] == FSI) depth++;
            else if (classes[i] == PDI && --depth == 0) return i;
        }
        return end;
    }

    /**
     * The levels of one paragraph.
     *
     * @param last the level of the paragraph before it
     * @param otherwise the level that the program asks for
     */
    private void paragraph(int from, int to, int base, int last, byte[] given, int otherwise) {
        byte[] kinds = Arrays.copyOfRange(classes, from, to);
        explicit(from, to, base, kinds, given, otherwise);
        int length = to - from;
        byte[] deep = Arrays.copyOfRange(levels, from, to);
        for (int i = 0; i < length; i++) {
            switch (kinds[i]) {
                case L, EN -> isLeft = true;
                case R, AL -> isRight = true;
                case AN -> isNumber = true;
                case NSM -> {}
                default -> isBetween = true;
            }
            byte own = classes[from + i];
            if (own == RLI) isRight = true;
            else if (own == LRI) isLeft = true;
            else if (own == FSI) {
                if (strong(from + i + 1, close(from + i, to), 0) == 1) isRight = true;
                else isLeft = true;
            }
        }
        // The parts that belong together: an isolate goes on after its end.
        boolean[] done = new boolean[length];
        int[] places = new int[length];
        for (int i = 0; i < length; i++) {
            if (done[i] || isRemoved(kinds[i])) continue;
            int count = 0;
            int level = deep[i];
            int before = base;
            boolean isFirst = true;
            for (int k = i - 1; k >= 0; k--) {
                if (isRemoved(kinds[k])) continue;
                before = deep[k];
                isFirst = false;
                break;
            }
            int at = i;
            int after = base;
            while (true) {
                int end = -1;
                while (at < length && (isRemoved(kinds[at]) || deep[at] == level)) {
                    if (!isRemoved(kinds[at])) {
                        done[at] = true;
                        places[count++] = at;
                        end = at;
                    }
                    at++;
                }
                if (isInitiator(classes[from + end])) {
                    end = close(from + end, to) - from;
                    if (end < length && deep[end] == level && !done[end]) {
                        at = end;
                        continue;
                    }
                    if (end >= length) break;
                }
                after = at < length ? deep[at] : base;
                break;
            }
            boolean isStart = isFirst && level == base;
            resolve(from, kinds, places, count, level, isStart ? isExplicit ? base : last : -1, Math.max(before, level) & 1,
                    Math.max(after, level) & 1, isStart && last == 1 && isRemoved(kinds[0]), given == null);
        }
        // What is removed goes with what is before it.
        int level = base;
        for (int i = length - 1; i >= 0; i--) {
            if (!isRemoved(classes[from + i])) {
                level = levels[from + i];
                break;
            }
        }
        for (int i = length - 1; i >= 0; i--) {
            if (isRemoved(classes[from + i])) levels[from + i] = (byte) level;
            else level = levels[from + i];
        }
        boolean isEnd = true;
        for (int i = length - 1; i >= 0; i--) {
            byte of = classes[from + i];
            if (of == B || of == S) isEnd = true;
            else if (of != WS && of != LRI && of != RLI && of != FSI && of != PDI && !isRemoved(of)) isEnd = false;
            if (isEnd) levels[from + i] = (byte) base;
        }
    }

    private static boolean isInitiator(byte of) {
        return of == LRI || of == RLI || of == FSI;
    }

    private static boolean isRemoved(byte of) {
        return of == BN || of == LRE || of == RLE || of == LRO || of == RLO || of == PDF;
    }

    private static boolean isNeutral(byte of) {
        return of == B || of == S || of == WS || of == ON || of == LRI || of == RLI || of == FSI || of == PDI;
    }

    /** The levels that the control characters give, or those that the program asks for. */
    private void explicit(int from, int to, int base, byte[] kinds, byte[] given, int otherwise) {
        if (given != null) {
            for (int i = from; i < to; i++) {
                int level = given[i] < 0 ? -given[i] : given[i];
                if (given[i] == -128) level = 0;
                if (given[i] == 0) level = Math.max(otherwise, this.base);
                else if (level > DEEPEST) level = this.base;
                if (level < base && classes[i] != B) throw new IllegalArgumentException("level " + level + " out of bounds at " + i);
                if (given[i] < 0) kinds[i - from] = (level & 1) == 0 ? L : R;
                else if (kinds[i - from] == LRE || kinds[i - from] == LRO) isLeft = true;
                else if (kinds[i - from] == RLE || kinds[i - from] == RLO) isRight = true;
                else if (kinds[i - from] == AN) isBetween = true;
                levels[i] = (byte) level;
                shown[i] = given[i] < 0 ? (byte) (level | 0x80) : (byte) level;
                isBracket |= given[i] < 0 && PAIRS.indexOf(text[i]) >= 0;
                if (level == this.base) continue;
                if ((level & 1) == 0) isLeft = true;
                else isRight = true;
            }
            return;
        }
        int written = base;
        int[] stack = new int[DEEPEST + 2];
        int top = 0;
        stack[0] = base;
        int isolates = 0;
        int embeddings = 0;
        int valid = 0;
        for (int i = from; i < to; i++) {
            byte of = classes[i];
            int now = stack[top];
            int level = now & 0xFF;
            switch (of) {
                case LRE, RLE, LRO, RLO -> {
                    int next = of == LRE || of == LRO ? (level + 2) & ~1 : (level + 1) | 1;
                    levels[i] = (byte) level;
                    if (next <= DEEPEST && isolates == 0 && embeddings == 0) {
                        stack[++top] = next | (of == LRO ? 0x100 : of == RLO ? 0x200 : 0);
                    } else if (isolates == 0) embeddings++;
                }
                case LRI, RLI, FSI -> {
                    levels[i] = (byte) level;
                    boolean isRight = of == RLI || of == FSI && strong(i + 1, close(i, to), 0) == 1;
                    int next = isRight ? (level + 1) | 1 : (level + 2) & ~1;
                    if (next <= DEEPEST && isolates == 0 && embeddings == 0) {
                        valid++;
                        stack[++top] = next | 0x400;
                    } else isolates++;
                }
                case PDI -> {
                    if (isolates > 0) isolates--;
                    else if (valid > 0) {
                        embeddings = 0;
                        while ((stack[top] & 0x400) == 0) top--;
                        top--;
                        valid--;
                    }
                    now = stack[top];
                    levels[i] = (byte) now;
                    level = levels[i];
                }
                case PDF -> {
                    if (isolates == 0) {
                        if (embeddings > 0) embeddings--;
                        else if ((stack[top] & 0x400) == 0 && top > 0) top--;
                    }
                    levels[i] = (byte) stack[top];
                }
                case B -> {
                    levels[i] = (byte) base;
                    level = base;
                    now = base;
                }
                case BN -> levels[i] = (byte) level;
                default -> {
                    levels[i] = (byte) level;
                    if ((now & 0x300) != 0) kinds[i - from] = (now & 0x100) != 0 ? L : R;
                }
            }
            if (!isRemoved(of)) written = (now & 0x300) != 0 ? level | 0x80 : level;
            shown[i] = (byte) (isInitiator(of) || of == PDI ? level : written);
            isBracket |= shown[i] < 0 && PAIRS.indexOf(text[i]) >= 0;
            if (isInitiator(of) || of == PDI) {
                if ((level & 1) == 0) isLeft = true;
                else isRight = true;
                previous = level;
            } else if (of != B && !isRemoved(of) && level != previous) {
                if ((level & 1) == 0) isLeft = true;
                else isRight = true;
                previous = level;
            }
        }
    }

    /**
     * The levels of characters that belong together.
     *
     * @param first the direction before the text if they are at its start, else -1
     * @param before the direction before them
     * @param after the direction after them
     * @param isLate whether a character that is removed is at the start of a paragraph after one from right to left
     */
    private void resolve(int from, byte[] kinds, int[] places, int count, int level, int first, int before, int after,
            boolean isLate, boolean isPaired) {
        byte sos = before == 0 ? L : R;
        byte eos = after == 0 ? L : R;
        byte[] k = new byte[count];
        for (int i = 0; i < count; i++) k[i] = kinds[places[i]];
        if (isLate) sos = R;
        byte last = sos;
        for (int i = 0; i < count; i++) {
            if (k[i] == NSM) k[i] = isInitiator(last) || last == PDI ? ON : last;
            last = k[i];
        }
        byte start = first < 0 ? sos : first == 0 ? L : R;
        int begin = 0;
        while (begin < count && kinds[places[begin]] == NSM) begin++;
        byte strong = start;
        for (int i = 0; i < count; i++) {
            if (k[i] == L || k[i] == R || k[i] == AL) strong = k[i];
            else if (k[i] == EN && strong == AL) k[i] = AN;
        }
        for (int i = 0; i < count; i++) if (k[i] == AL) k[i] = R;
        for (int i = 1; i < count - 1; i++) {
            if (k[i] == ES && k[i - 1] == EN && k[i + 1] == EN) k[i] = EN;
            else if (k[i] == CS && (k[i - 1] == EN || k[i - 1] == AN) && k[i + 1] == k[i - 1]) k[i] = k[i - 1];
        }
        for (int i = 0; i < count; i++) {
            if (k[i] != ET) continue;
            int end = i;
            while (end < count && k[end] == ET) end++;
            boolean isNumber = i > 0 && k[i - 1] == EN || end < count && k[end] == EN;
            Arrays.fill(k, i, end, isNumber ? EN : ON);
            i = end - 1;
        }
        for (int i = 0; i < count; i++) if (k[i] == ES || k[i] == CS) k[i] = ON;
        strong = start;
        for (int i = begin; i < count; i++) {
            if (k[i] == L || k[i] == R) strong = k[i];
            else if (k[i] == EN && strong == L) k[i] = L;
        }
        if (isPaired) {
            brackets(from, k, places, count, first >= 0 ? first : level, first < 0 ? sos : start, begin, first < 0 || first == (level & 1));
        }
        for (int i = 0; i < count; i++) {
            if (!isNeutral(k[i])) continue;
            int end = i;
            while (end < count && isNeutral(k[end])) end++;
            byte left = i == 0 ? sos : k[i - 1] == L ? L : R;
            byte right = end == count ? eos : k[end] == L ? L : R;
            Arrays.fill(k, i, end, left == right ? left : (level & 1) == 0 ? L : R);
            i = end - 1;
        }
        for (int i = 0; i < count; i++) {
            int to = level;
            if ((level & 1) == 0) to += k[i] == R ? 1 : k[i] == L ? 0 : 2;
            else if (k[i] != R) to++;
            levels[from + places[i]] = (byte) to;
        }
    }

    /** Brackets go with the strong characters between them, or before them. */
    private void brackets(int from, byte[] k, int[] places, int count, int level, byte sos, int begin, boolean isSame) {
        int[] open = new int[2 * count];
        int[] close = new int[2 * count];
        int top = 0;
        int[] ends = new int[count];
        for (int i = 0; i < count; i++) {
            if (k[i] != ON) continue;
            int at = PAIRS.indexOf(text[from + places[i]]);
            if (at < 0) continue;
            if (at % 2 == 0) {
                char end = PAIRS.charAt(at + 1);
                // These two are equal, and only the one that is used is gone then.
                if (end == '\u232a' || end == '\u3009') {
                    open[top] = i;
                    close[top++] = end == '\u232a' ? '\u3009' : '\u232a';
                }
                open[top] = i;
                close[top++] = end;
            } else {
                for (int n = top - 1; n >= 0; n--) {
                    if (close[n] != text[from + places[i]]) continue;
                    ends[open[n]] = i;
                    boolean isEmpty = true;
                    for (int c = open[n] + 1; c < i; c++) isEmpty &= isNeutral(k[c]);
                    top = !isEmpty && n > 0 && open[n - 1] == open[n] ? n - 1 : n;
                    break;
                }
            }
        }
        byte own = (level & 1) == 0 ? L : R;
        for (int i = 0; i < count; i++) {
            if (ends[i] == 0) continue;
            byte found = 0;
            boolean isOther = false;
            boolean isOwn = false;
            for (int n = i + 1; n < ends[i]; n++) {
                if (isNeutral(k[n])) continue;
                byte is = k[n] == L ? L : R;
                if (is == own) isOwn = true;
                else isOther = true;
            }
            byte to;
            if (isOwn) to = own;
            else if (isOther) {
                byte is = sos;
                for (int n = i - 1; n >= begin; n--) {
                    if (isNeutral(k[n])) continue;
                    is = k[n] == L ? L : R;
                    break;
                }
                to = is;
            } else continue;
            k[i] = to;
            k[ends[i]] = to;
            if (!isOwn || !isSame) continue;
            for (int n = i + 1; n < count && classes[from + places[n]] == NSM; n++) k[n] = to;
            for (int n = ends[i] + 1; n < count && classes[from + places[n]] == NSM; n++) k[n] = to;
        }
    }
}
