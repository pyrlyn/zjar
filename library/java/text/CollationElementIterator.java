package java.text;

import java.util.Arrays;
import sun.util.resources.Texts;

public final class CollationElementIterator {
    public static final int NULLORDER = 0xFFFFFFFF;

    private final RuleBasedCollator owner;
    private final CollationOrders orders;
    private String text;
    /** The part of the text that is taken apart now. */
    private int from;
    private int to;
    private String part;
    private int at;
    private int mode;
    /** What follows the last order that was given for a character without rules, whichever way the reader goes on. 0 for nothing. */
    private int waiting;
    /** The orders of one character that were not given yet, and which is next. */
    private int[] some;
    private int next;

    CollationElementIterator(String text, RuleBasedCollator owner, CollationOrders orders) {
        this.owner = owner;
        this.orders = orders;
        mode = owner.getDecomposition();
        this.text = text.isEmpty() ? "" : text;
        part = "";
    }

    CollationElementIterator(CharacterIterator text, RuleBasedCollator owner, CollationOrders orders) {
        this(all(text), owner, orders);
    }

    /** The text as the collator compares it. */
    static String apart(String text, int decomposition) {
        return decomposition == Collator.NO_DECOMPOSITION ? text : Normalizer.normalize(text, decomposition == Collator.CANONICAL_DECOMPOSITION ? Normalizer.Form.NFD : Normalizer.Form.NFKD);
    }

    private static String all(CharacterIterator source) {
        CharacterIterator text = (CharacterIterator) source.clone();
        // Java 17 looks for a character before the first one.
        if (text.getBeginIndex() != 0) Texts.stop("a collator for a CharacterIterator that begins at " + text.getBeginIndex());
        StringBuilder all = new StringBuilder();
        for (char c = text.first(); text.getIndex() < text.getEndIndex(); c = text.next()) all.append(c);
        return all.toString();
    }

    public void reset() {
        mode = owner.getDecomposition();
        move(0);
        some = null;
        waiting = 0;
    }

    public void setText(String source) {
        if (source == null) throw new IllegalArgumentException();
        text = source;
        reset();
    }

    public void setText(CharacterIterator source) {
        setText(source == null ? null : all(source));
    }

    public int getOffset() {
        return at < part.length() ? from : to;
    }

    public void setOffset(int newOffset) {
        some = null;
        waiting = 0;
        mode = owner.getDecomposition();
        if (newOffset < 0 || newOffset > text.length()) throw new IllegalArgumentException();
        move(newOffset);
        if (newOffset == 0 || newOffset == text.length()) return;
        int c = nextCharacter();
        move(newOffset);
        if (!orders.isInString(c)) return;
        // In the middle of a string that has an order of its own: goes to where it begins.
        c = previousCharacter();
        while (c >= 0 && orders.isInString(c)) c = previousCharacter();
        if (c >= 0) {
            nextCharacter();
            if (orders.turnsVowels && at >= part.length()) {
                int after = nextCharacter();
                if (after >= 0) previousCharacter();
                if (changePlaces(c, after)) previousCharacter();
            }
        }
        int last = getOffset();
        while (getOffset() <= newOffset) {
            last = getOffset();
            next();
        }
        some = null;
        waiting = 0;
        move(last);
    }

    private void move(int to) {
        from = to;
        this.to = to;
        part = "";
        at = 0;
    }

    public int next() {
        if (some != null) {
            if (next < some.length) return level(some[next++]);
            some = null;
        } else if (waiting != 0) {
            return waiting();
        }
        int c = nextCharacter();
        if (c < 0) return NULLORDER;
        int value = orders.of(c);
        if (value == CollationOrders.NONE) {
            waiting = c;
            return CollationOrders.UNKNOWN;
        }
        if (value >>> 24 == CollationOrders.STRINGS) value = longest(c, value, true);
        if (orders.turnsVowels) {
            int consonant = nextCharacter();
            if (changePlaces(c, consonant)) {
                some = both(all(consonant, true), all(value));
                next = 1;
                return level(some[0]);
            }
            if (consonant >= 0) previousCharacter();
        }
        if (value != CollationOrders.NONE && value >>> 24 == CollationOrders.EXPANSIONS) {
            some = orders.expansion(value);
            next = 1;
            return level(some[0]);
        }
        return level(value);
    }

    public int previous() {
        if (some != null) {
            if (next > 0) return level(some[--next]);
            some = null;
        } else if (waiting != 0) {
            return waiting();
        }
        int c = previousCharacter();
        if (c < 0) return NULLORDER;
        int value = orders.of(c);
        if (value == CollationOrders.NONE) {
            waiting = CollationOrders.UNKNOWN;
            return c;
        }
        if (value >>> 24 == CollationOrders.STRINGS) value = longest(c, value, false);
        if (orders.turnsVowels && (c >= 0xE01 && c <= 0xE2E || c >= 0xE81 && c <= 0xEAE)) {
            int vowel = previousCharacter();
            if (changePlaces(vowel, c)) {
                some = both(all(value), all(vowel, false));
                next = some.length - 1;
                return level(some[next]);
            }
            // At the start of the text this goes past the consonant, as Java does.
            nextCharacter();
        }
        if (value != CollationOrders.NONE && value >>> 24 == CollationOrders.EXPANSIONS) {
            some = orders.expansion(value);
            next = some.length - 1;
            return level(some[next]);
        }
        return level(value);
    }

    /** The order of the longest string that goes on from the character `first`, just read. */
    private int longest(int first, int value, boolean forward) {
        CollationOrders.Strings strings = orders.strings(value);
        // A character that is only taken for the one in the strings.
        if (first != strings.character) return strings.single;
        StringBuilder seen = new StringBuilder();
        int startFrom = from, startTo = to, startAt = at;
        String startPart = part;
        int found = strings.single;
        int bestFrom = from, bestTo = to, bestAt = at;
        String bestPart = part;
        for (int count = 1; count < strings.longest; count++) {
            int c = forward ? nextCharacter() : previousCharacter();
            if (c < 0) break;
            if (forward) seen.appendCodePoint(c); else seen.insert(0, Character.toChars(c));
            int its = strings.of(seen, forward);
            if (its == CollationOrders.NONE) continue;
            found = its;
            bestFrom = from;
            bestTo = to;
            bestAt = at;
            bestPart = part;
        }
        from = bestFrom;
        to = bestTo;
        at = bestAt;
        part = bestPart;
        return found;
    }

    private int level(int order) {
        int strength = owner.getStrength();
        return strength == Collator.PRIMARY ? order & 0xFFFF0000 : strength == Collator.SECONDARY ? order & 0xFFFFFF00 : order;
    }

    /** Whether they are a vowel of Thai or Lao that is written before its consonant, and a consonant of the same script. */
    private static boolean changePlaces(int vowel, int consonant) {
        return vowel >= 0xE40 && vowel <= 0xE44 && consonant >= 0xE01 && consonant <= 0xE2E
            || vowel >= 0xEC0 && vowel <= 0xEC4 && consonant >= 0xE81 && consonant <= 0xEAE;
    }

    private static int[] both(int[] first, int[] second) {
        int[] both = Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, both, first.length, second.length);
        return both;
    }

    /** The orders of `c`, which was just read. */
    private int[] all(int c, boolean forward) {
        int value = orders.of(c);
        return all(value != CollationOrders.NONE && value >>> 24 == CollationOrders.STRINGS ? longest(c, value, forward) : value);
    }

    private int[] all(int value) {
        return value != CollationOrders.NONE && value >>> 24 == CollationOrders.EXPANSIONS ? orders.expansion(value) : new int[]{value};
    }

    private int waiting() {
        int order = waiting;
        waiting = 0;
        if (order > 0xFFFF && order < CollationOrders.UNKNOWN) {
            waiting = Character.lowSurrogate(order);
            order = Character.highSurrogate(order);
        }
        return order << 16;
    }

    private int nextCharacter() {
        if (at >= part.length()) {
            if (to >= text.length()) {
                from = to;
                part = "";
                at = 0;
                return -1;
            }
            from = to;
            to += Character.charCount(text.codePointAt(to));
            if (mode != Collator.NO_DECOMPOSITION) while (to < text.length() && !Normalizer.isStart(text.codePointAt(to), mode == Collator.FULL_DECOMPOSITION)) to += Character.charCount(text.codePointAt(to));
            part = apart(text.substring(from, to), mode);
            at = 0;
        }
        int c = part.codePointAt(at);
        at += Character.charCount(c);
        return c;
    }

    private int previousCharacter() {
        if (at <= 0) {
            if (from <= 0) {
                to = from;
                part = "";
                return -1;
            }
            to = from;
            do from -= Character.charCount(text.codePointBefore(from)); while (mode != Collator.NO_DECOMPOSITION && from > 0 && !Normalizer.isStart(text.codePointAt(from), mode == Collator.FULL_DECOMPOSITION));
            part = apart(text.substring(from, to), mode);
            at = part.length();
        }
        int c = part.codePointBefore(at);
        at -= Character.charCount(c);
        return c;
    }

    public static final int primaryOrder(int order) {
        return order >>> 16;
    }

    public static final short secondaryOrder(int order) {
        return (short) (order >> 8 & 0xFF);
    }

    public static final short tertiaryOrder(int order) {
        return (short) (order & 0xFF);
    }

    public int getMaxExpansion(int order) {
        return orders.longestThatEnds(order);
    }
}
