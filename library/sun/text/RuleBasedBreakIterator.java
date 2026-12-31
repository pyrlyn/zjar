package sun.text;

import java.text.BreakIterator;
import java.text.CharacterIterator;
import java.text.StringCharacterIterator;
import sun.util.resources.Texts;

/** Finds the ends of the parts of a text with one of the machines in BreakTable. */
public class RuleBasedBreakIterator extends BreakIterator {
    public static final int CHARACTERS = 0;
    public static final int WORDS = 1;
    public static final int LINES = 2;
    public static final int SENTENCES = 3;

    /** One of the machines. It never changes. */
    private static final class Machine {
        private static final Machine[] ALL = new Machine[4];
        /** Instead of the number of the next state: the part ends. */
        private static final int ENDS = 0x80;

        final boolean words;
        final boolean sentences;
        /** The first character of each run of characters of one class, and that class. */
        final int[] starts;
        final byte[] classes;
        final int count;
        private final String next;
        /** The states in which something ends behind the last character if the next one does not belong to it. */
        private final long here;
        /** The states that there can be after a character of a class, whatever was before it. */
        private final long[] after;
        final int mark;
        final int other;
        final int stop;
        final int space;
        final int quote;
        final int open;
        final int close;
        final int hyphen;
        final int done;

        static synchronized Machine of(int kind) {
            if (ALL[kind] == null) ALL[kind] = new Machine(kind);
            return ALL[kind];
        }

        private Machine(int kind) {
            words = kind == WORDS;
            sentences = kind == SENTENCES;
            String runs = BreakTable.CHARACTERS[kind];
            count = runs.charAt(0);
            starts = new int[runs.length() / 2];
            classes = new byte[starts.length];
            for (int i = 0; i < starts.length; i++) {
                char first = runs.charAt(2 * i + 1);
                starts[i] = (first & 0xFF) << 16 | runs.charAt(2 * i + 2);
                classes[i] = (byte) (first >> 8);
            }
            next = BreakTable.MACHINES[kind];
            long ends = 0;
            for (int i = 0; i < next.length(); i++) {
                char to = next.charAt(i);
                if ((to & 0xFF) != ENDS && (to >> 8 & 15) == 0) ends |= 1L << (to & 0xFF);
            }
            here = ends;
            after = new long[count];
            for (int c = 0; c < count; c++) after[c] = after(-1L, c);
            mark = classOf(0x964);
            other = classOf('-');
            stop = classOf('.');
            space = classOf(' ');
            quote = classOf('"');
            open = classOf('(');
            close = classOf(')');
            hyphen = classOf(0xAD);
            done = classOf(CharacterIterator.DONE);
        }

        int classOf(int c) {
            int low = 0;
            int high = starts.length;
            while (high - low > 1) {
                int middle = low + high >>> 1;
                if (starts[middle] <= c) low = middle; else high = middle;
            }
            return classes[low];
        }

        char next(int state, int of) {
            return next.charAt(state * (count + 1) + of);
        }

        private long after(long before, int c) {
            // Something can also begin with it.
            long all = 0;
            for (int state = 0; state * (count + 1) < next.length(); state++) {
                if (state != 0 && (before >> state & 1) == 0) continue;
                int to = next(state, c) & 0xFF;
                if (to != ENDS) all |= 1L << to;
            }
            return all;
        }

        /** Whether there is always a break before `third`, whatever was before the two other ones. */
        boolean isApart(int first, int second, int third) {
            for (long states = after(after[first], second); states != 0; states &= states - 1) {
                int state = Long.numberOfTrailingZeros(states);
                char to = next(state, third);
                if ((here >> state & 1) == 0 || (to & 0xFF) != ENDS || to >> 8 != 1) return false;
            }
            return true;
        }
    }

    private final int kind;
    private final Machine machine;
    private CharacterIterator text = new StringCharacterIterator("");
    /** What the last call of previous() or following() found, or -1. Java goes on from there if it can, and in sentences this can be seen. */
    private int kept = -1;

    public RuleBasedBreakIterator(int kind) {
        this.kind = kind;
        machine = Machine.of(kind);
    }

    @Override
    public Object clone() {
        RuleBasedBreakIterator other = (RuleBasedBreakIterator) super.clone();
        other.text = (CharacterIterator) text.clone();
        return other;
    }

    @Override
    public boolean equals(Object that) {
        return that instanceof RuleBasedBreakIterator && kind == ((RuleBasedBreakIterator) that).kind && text.equals(((RuleBasedBreakIterator) that).text);
    }

    @Override
    public String toString() {
        return "[checksum=0x" + Long.toHexString(hashCode() & 0xFFFFFFFFL) + ']';
    }

    @Override
    public int hashCode() {
        return BreakTable.HASHES[kind];
    }

    @Override
    public int first() {
        text.first();
        return text.getIndex();
    }

    @Override
    public int last() {
        text.setIndex(text.getEndIndex());
        return text.getIndex();
    }

    @Override
    public int next(int n) {
        int at = current();
        for (; n > 0; n--) at = next();
        for (; n < 0; n++) at = previous();
        return at;
    }

    @Override
    public int next() {
        int at = text.getIndex();
        if (at == text.getEndIndex()) return DONE;
        return move(end(at));
    }

    @Override
    public int previous() {
        int at = text.getIndex();
        if (at == text.getBeginIndex()) return DONE;
        kept = move(last(kept >= 0 && kept < at ? kept : safe(at), at));
        return kept;
    }

    @Override
    public int following(int offset) {
        check(offset);
        if (offset == text.getEndIndex()) {
            text.setIndex(offset);
            kept = -1;
            return DONE;
        }
        int found = behind(kept >= 0 && kept < offset ? kept : safe(offset + 1), offset);
        if (isWithin(offset)) {
            // Java reads the halves as characters of their own here, and what it finds then depends on where it begins.
            boolean isSame = !machine.words || found == offset + 1;
            for (int at = offset; isSame && at >= offset - 4 && at >= text.getBeginIndex(); at--) isSame = behind(at, offset) == found;
            if (!isSame) Texts.stop("a break after a place within a surrogate pair");
        }
        kept = move(found);
        return kept;
    }

    @Override
    public int preceding(int offset) {
        check(offset);
        text.setIndex(offset);
        return previous();
    }

    @Override
    public boolean isBoundary(int offset) {
        check(offset);
        return offset == text.getBeginIndex() || following(offset - 1) == offset;
    }

    @Override
    public int current() {
        return text.getIndex();
    }

    @Override
    public CharacterIterator getText() {
        return text;
    }

    @Override
    public void setText(CharacterIterator newText) {
        newText.setIndex(newText.getBeginIndex());
        text = newText;
        kept = -1;
    }

    private void check(int offset) {
        if (offset < text.getBeginIndex() || offset > text.getEndIndex()) throw new IllegalArgumentException("offset out of bounds");
    }

    private int move(int to) {
        text.setIndex(to);
        return to;
    }

    private int behind(int from, int offset) {
        int at = from;
        while (at <= offset) at = end(at);
        return at;
    }

    private int last(int from, int before) {
        for (int at = from; ; ) {
            int end = end(at);
            if (end >= before) return at;
            at = end;
        }
    }

    /** The end of the part that begins at `at`, which is not the end of the text. */
    private int end(int at) {
        int end = text.getEndIndex();
        int state = 0;
        // Where the part can still end. No machine needs more.
        int first = 0;
        int second = 0;
        while (true) {
            int c = machine.count;
            int behind = at;
            if (at < end) {
                int character = text.setIndex(at);
                behind++;
                if (Character.isHighSurrogate((char) character) && behind < end) {
                    char low = text.setIndex(behind);
                    if (Character.isLowSurrogate(low)) {
                        character = Character.toCodePoint((char) character, low);
                        behind++;
                    }
                }
                c = machine.classOf(character);
            }
            char to = machine.next(state, c);
            int one = place(to >> 8 & 15, behind, first, second);
            if ((to & 0xFF) == Machine.ENDS) return one;
            second = place(to >> 12, behind, first, second);
            first = one;
            state = to & 0xFF;
            at = behind;
        }
    }

    private static int place(int number, int behind, int first, int second) {
        return number == 0 ? behind : number == 1 ? first : second;
    }

    private boolean isWithin(int at) {
        return at > text.getBeginIndex() && at < text.getEndIndex() && Character.isLowSurrogate(text.setIndex(at)) && Character.isHighSurrogate(text.setIndex(at - 1));
    }

    /**
     * A place before `before` from which the parts are to be found again. Where Java has a break after going back in sentences that it
     * does not have when it goes on, this is the place where Java begins again.
     */
    private int safe(int before) {
        int begin = text.getBeginIndex();
        int next = -1;
        int afterNext = -1;
        int behind = before;
        // How much was read of ". ) DANDA" from its end: nothing, the last one, a space, a closing mark, or the full stop.
        int state = 0;
        int stop = 0;
        boolean hyphen = false;
        // The whole character, if the place is within one.
        for (int at = isWithin(before) ? before + 1 : before; at > begin; ) {
            int end = at--;
            int character = text.setIndex(at);
            if (Character.isLowSurrogate((char) character) && at > begin) {
                char high = text.setIndex(at - 1);
                if (Character.isHighSurrogate(high)) {
                    character = Character.toCodePoint(high, (char) character);
                    at--;
                }
            }
            int c = machine.classOf(character);
            if (machine.sentences) {
                // Java takes this character for the end of the text.
                if (c == machine.done) return at;
                if (c == machine.hyphen) {
                    hyphen = true;
                } else if (state == 4) {
                    if (at == begin) return begin;
                    if (text.setIndex(at - 1) == CharacterIterator.DONE) return at - 1;
                    return hyphen ? at : stop;
                } else if (c == machine.mark || c == machine.other) {
                    state = 1;
                } else if (state != 0) {
                    if (c == machine.stop) {
                        state = 4;
                        stop = at;
                        hyphen = false;
                    } else if (c == machine.close || c == machine.quote && state != 1) {
                        state = 3;
                    } else if (c != machine.quote && (c != machine.open || state != 1)) {
                        state = c == machine.space && state != 3 ? 2 : 0;
                    }
                }
            }
            if (afterNext >= 0 && !machine.sentences && machine.isApart(c, next, afterNext)) return behind;
            afterNext = next;
            next = c;
            behind = end;
        }
        return begin;
    }
}
