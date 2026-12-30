package java.util.regex;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

public final class Pattern implements Serializable {
    public static final int UNIX_LINES = 1;
    public static final int CASE_INSENSITIVE = 2;
    public static final int COMMENTS = 4;
    public static final int MULTILINE = 8;
    public static final int LITERAL = 16;
    public static final int DOTALL = 32;
    public static final int UNICODE_CASE = 64;
    public static final int CANON_EQ = 128;
    public static final int UNICODE_CHARACTER_CLASS = 256;

    private static final long serialVersionUID = 5073258162644648461L;

    private final String pattern;
    /** As the program gave them, without what the pattern says itself. */
    private final int flags;
    private transient int allFlags;
    /** What the matcher runs: see `Compiler`. */
    transient int[] code;
    transient int[][] sets;
    /** Four words for each set, with a bit for each character below U+0080 that is in it. */
    transient int[] low;
    /** The set or the character that each match begins with, or -1. */
    transient int firstSet;
    transient int firstUnit;
    transient String[] names;
    transient int groups;
    transient int slots;
    transient int loops;
    transient int least;
    transient boolean wide;
    transient boolean begins;

    private Pattern(String pattern, int flags) {
        if ((flags & ~511) != 0) throw new IllegalArgumentException("Unknown flag 0x" + Integer.toHexString(flags));
        this.pattern = pattern;
        if ((flags & UNICODE_CHARACTER_CLASS) != 0) flags |= UNICODE_CASE;
        this.flags = flags;
        compile();
    }

    private void compile() {
        Compiler compiler = new Compiler(pattern, pattern.isEmpty() ? flags & ~CANON_EQ : flags);
        allFlags = compiler.flags;
        code = compiler.code;
        sets = compiler.sets;
        low = new int[4 * sets.length];
        for (int i = 0; i < sets.length && sets[i] != null; i++) {
            int[] set = sets[i];
            for (int k = 0; k < set.length; k += 2) for (int c = set[k]; c < set[k + 1] && c < 0x80; c++) low[4 * i + (c >> 5)] |= 1 << c;
        }
        int pc = 0;
        while (code[pc] == Compiler.OPEN) pc += 2;
        firstSet = code[pc] == Compiler.SET || code[pc] == Compiler.REPEAT_SET && code[pc + 2] > 0 ? code[pc + 1] : -1;
        firstUnit = code[pc] == Compiler.CHAR ? code[pc + 1] : -1;
        names = compiler.names;
        groups = compiler.groups;
        slots = compiler.slots;
        loops = compiler.loops;
        least = compiler.least;
        wide = compiler.wide;
        begins = compiler.begins;
    }

    public static Pattern compile(String regex) {
        return new Pattern(regex, 0);
    }

    public static Pattern compile(String regex, int flags) {
        return new Pattern(regex, flags);
    }

    public String pattern() {
        return pattern;
    }

    public String toString() {
        return pattern;
    }

    public Matcher matcher(CharSequence input) {
        if (code == null) compile();
        return new Matcher(this, input);
    }

    public int flags() {
        return allFlags;
    }

    public static boolean matches(String regex, CharSequence input) {
        return compile(regex).matcher(input).matches();
    }

    public String[] split(CharSequence input, int limit) {
        List<String> parts = new ArrayList<>();
        Matcher matcher = matcher(input);
        int at = 0;
        while (matcher.find() && (limit <= 0 || parts.size() < limit - 1)) {
            // Nothing at the start does not make a first part.
            if (matcher.end() == 0) continue;
            parts.add(input.subSequence(at, matcher.start()).toString());
            at = matcher.end();
        }
        parts.add(input.subSequence(at, input.length()).toString());
        int count = parts.size();
        if (limit == 0) while (count > 1 && parts.get(count - 1).isEmpty()) count--;
        if (count == 1 && limit == 0 && at != 0 && parts.get(0).isEmpty()) count = 0;
        return parts.subList(0, count).toArray(new String[count]);
    }

    public String[] split(CharSequence input) {
        return split(input, 0);
    }

    public static String quote(String s) {
        if (s.indexOf("\\E") < 0) return "\\Q" + s + "\\E";
        return "\\Q" + s.replace("\\E", "\\E\\\\E\\Q") + "\\E";
    }

    public Predicate<String> asPredicate() {
        return s -> matcher(s).find();
    }

    public Predicate<String> asMatchPredicate() {
        return s -> matcher(s).matches();
    }

    public Stream<String> splitAsStream(CharSequence input) {
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(new Parts(this, input), Spliterator.ORDERED | Spliterator.NONNULL), false);
    }

    /** What `split` gives, one after the other. */
    private static final class Parts implements Iterator<String> {
        private final Pattern pattern;
        private final CharSequence input;
        private Matcher matcher;
        private int at;
        private String next;
        /** Empty parts before the next, which are there only when it is. */
        private int empty;

        Parts(Pattern pattern, CharSequence input) {
            this.pattern = pattern;
            this.input = input;
        }

        public boolean hasNext() {
            if (matcher == null) {
                matcher = pattern.matcher(input);
                if (input.length() == 0) {
                    next = "";
                    at = 1;
                }
            }
            while (next == null && at <= input.length()) {
                boolean found = matcher.find();
                if (found && matcher.end() == 0) continue;
                int begin = at;
                at = found ? matcher.end() : input.length() + 1;
                String part = input.subSequence(begin, found ? matcher.start() : input.length()).toString();
                if (part.isEmpty()) empty++;
                else next = part;
                if (!found && begin == 0 && part.isEmpty()) next = "";
            }
            return next != null;
        }

        public String next() {
            if (!hasNext()) throw new NoSuchElementException();
            if (empty > 0) {
                empty--;
                return "";
            }
            String part = next;
            next = null;
            return part;
        }
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        allFlags = flags;
        // The others wait for the first matcher, so a wrong one fails only there.
        if (pattern.isEmpty()) compile();
    }
}
