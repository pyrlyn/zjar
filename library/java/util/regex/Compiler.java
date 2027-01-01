package java.util.regex;

import java.util.Arrays;
import sun.text.CharacterGroups;
import sun.text.CharacterNames;

/**
 * Reads a pattern and writes the instructions that `Matcher` runs. All jumps are relative, so an instruction can be put
 * before a finished part without a change to that part.
 */
final class Compiler {
    /** The end of a pattern and of a part that runs on its own. */
    static final int ACCEPT = 0;
    /** The character. */
    static final int CHAR = 1;
    /** The number of a set. */
    static final int SET = 2;
    /** The number of a set, how often at least and at most, and which of the ways below. */
    static final int REPEAT_SET = 3;
    /** Goes on here, and if that fails, this much further. */
    static final int SPLIT = 4;
    /** The same with the later place first. */
    static final int SPLIT_LATER = 5;
    static final int JUMP = 6;
    /** Keeps the place in a slot. */
    static final int OPEN = 7;
    /** The slot with the begin of a group, and the slot of the group. */
    static final int CLOSE = 8;
    /** The first of two slots of a loop: how many rounds began, and where the last one did. */
    static final int LOOP_BEGIN = 9;
    /** The slots, at least, at most, the way, the number for `failed` or -1, and how far it is to the code after the loop. */
    static final int LOOP = 10;
    /** At least, at most, the way, the slot of a group or 0, and how far it is. Each round runs on its own. */
    static final int ROUNDS = 11;
    /** How far it is to the code after a part that runs on its own. */
    static final int ATOMIC = 12;
    /** 1 when the part may not match, and how far it is. */
    static final int AHEAD = 13;
    /** 1 when the part may not match, and 2 more to go by whole characters; the least and the greatest length, and how far it is. */
    static final int BEHIND = 14;
    /** The slot of a group and how to compare: 0 exactly, 1 without cases of ASCII, 2 without cases. */
    static final int REFERENCE = 15;
    static final int BEGIN = 16;
    static final int END = 17;
    /** 1 when it is the end of each line, and 1 when only \n ends a line. */
    static final int DOLLAR = 18;
    /** 1 when only \n ends a line. */
    static final int CARET = 19;
    static final int LAST_MATCH = 20;
    /** 1 when there may be no boundary, and 1 when words are those of Unicode. */
    static final int BOUNDARY = 21;

    /** What a reader sees as one character. */
    static final int GRAPHEME = 23;

    /** The end of a part that has to end where a look behind began. */
    static final int ACCEPT_BEHIND = 22;

    static final int GREEDY = 0;
    static final int LAZY = 1;
    static final int POSSESSIVE = 2;

    static final int MANY = Integer.MAX_VALUE;

    /**
     * What is known of the length of what matches: a list of the parts, and the numbers that `count` makes of them. The
     * numbers overflow as those of Java do, which counts a part on from what was before it, or from 0.
     */
    private static final class Measure {
        private static final int ADD = 0, STAR = 1, ANY = 2, CHOICE = 3, OPTIONAL = 4, REPEAT = 5, LOOP = 6, ATOM = 7;

        private int[] parts = new int[8];
        private int size;
        int least;
        int greatest;
        boolean bounded;
        /** Whether it can match in only one way. */
        boolean steady;

        private void put(int... words) {
            if (size + words.length > parts.length) parts = Arrays.copyOf(parts, 2 * (size + words.length));
            System.arraycopy(words, 0, parts, size, words.length);
            size += words.length;
        }

        void add(int least, int greatest) {
            put(ADD, least, greatest);
        }

        void add(Measure other) {
            put(Arrays.copyOf(other.parts, other.size));
        }

        /** Adds one character `min` times or more. */
        void star(int min) {
            put(STAR, min);
        }

        /** Adds something of any length. */
        void any() {
            put(ANY);
        }

        void choice(int least, int greatest, boolean bounded) {
            // Java begins with -1, which matters when the numbers overflow.
            put(CHOICE, least, Math.max(greatest, -1), bounded ? 1 : 0);
        }

        void optional(Measure other) {
            put(OPTIONAL, other.size);
            add(other);
        }

        void atomic(Measure other) {
            put(ATOM, other.size);
            add(other);
        }

        void repeat(Measure other, int min, int max) {
            other.count();
            put(REPEAT, other.least, other.greatest, other.bounded ? 1 : 0, other.steady && min == max ? 1 : 0, min, max);
        }

        /** Adds a loop: Java does not look at what follows it. */
        void loop() {
            put(LOOP);
        }

        Measure count() {
            least = 0;
            greatest = 0;
            bounded = true;
            steady = true;
            count(0, size);
            return this;
        }

        private void count(int from, int to) {
            // What was before the last choice: what follows one is counted from 0, and this is added at the end.
            int earlierLeast = 0, earlierGreatest = 0;
            boolean earlierBounded = true;
            for (int i = from; i < to;) {
                int kind = parts[i];
                if (kind != ADD && kind != ANY && kind != ATOM && (kind != REPEAT || parts[i + 4] == 0)) steady = false;
                if (kind == ADD) {
                    least += parts[i + 1];
                    greatest += parts[i + 2];
                    i += 3;
                } else if (kind == STAR) {
                    least += parts[i + 1];
                    greatest += MANY;
                    i += 2;
                } else if (kind == ANY) {
                    bounded = false;
                    i++;
                } else if (kind == CHOICE) {
                    earlierLeast += least + parts[i + 1];
                    earlierGreatest += greatest + parts[i + 2];
                    earlierBounded &= bounded && parts[i + 3] != 0;
                    least = 0;
                    greatest = 0;
                    bounded = true;
                    i += 4;
                } else if (kind == OPTIONAL || kind == ATOM) {
                    int saved = least, end = i + 2 + parts[i + 1];
                    count(i + 2, end);
                    if (kind == OPTIONAL) least = saved;
                    i = end;
                } else if (kind == REPEAT) {
                    int total = parts[i + 1] * parts[i + 5] + least;
                    least = total < least ? 0xFFFFFFF : total;
                    bounded &= parts[i + 3] != 0;
                    if (bounded) {
                        total = parts[i + 2] * parts[i + 6] + greatest;
                        if (total < greatest) bounded = false;
                        greatest = total;
                    }
                    i += 7;
                } else {
                    bounded = false;
                    break;
                }
            }
            least += earlierLeast;
            greatest += earlierGreatest;
            bounded &= earlierBounded;
        }
    }

    private final String pattern;
    private final int[] text;
    private final int length;
    private int at;
    int flags;

    int[] code = new int[32];
    private int size;
    int[][] sets = new int[4][];
    private int setCount;
    /** The names of the groups; null for one without. */
    String[] names = new String[4];
    int groups = 1;
    /** First those of the groups, then the others, which get their place at the end. */
    int slots;
    int loops;
    int least;
    /**
     * Whether a search does not begin between the halves of a character. That is so when a set can have characters above
     * U+FFFF or halves of them, or was made in a way that lets Java expect it.
     */
    boolean wide;
    /** Whether it can only match where a search begins: Java does not see that when a group is before it. */
    boolean begins = true;
    private boolean references;
    private boolean canonical;
    private Measure measure = new Measure();

    Compiler(String pattern, int flags) {
        this.pattern = pattern;
        this.flags = flags;
        int[] points = new int[pattern.length()];
        int count = 0;
        for (int i = 0; i < pattern.length(); count++) {
            points[count] = pattern.codePointAt(i);
            i += Character.charCount(points[count]);
        }
        canonical = has(Pattern.CANON_EQ);
        if (has(Pattern.LITERAL)) {
            text = points;
            length = count;
            while (at < length) literal(text[at++]);
        } else {
            // Zeros after it, for a look at the next characters, also after a \ at the end.
            text = new int[4 * count + 4];
            length = unquoted(points, count);
            choices();
            if (at != length) throw error(peek() == ')' ? "Unmatched closing ')'" : "Unexpected internal error");
        }
        emit(ACCEPT);
        begins &= code[0] == BEGIN;
        if (canonical) throw unsupported("CANON_EQ");
        least = measure.count().least;
        place();
    }

    /**
     * Gives the slots their places after those of the groups, and numbers to the loops that Java does not try twice at one
     * place: where a round failed once, it fails again, if what follows does not depend on more than the place.
     */
    private void place() {
        int inside = 0;
        for (int i = 0; i < size; i += lengthOf(code[i])) {
            int op = code[i];
            if (op == OPEN || op == CLOSE || op == LOOP_BEGIN || op == LOOP) code[i + 1] += 2 * groups;
            if (i < inside) continue;
            if (op == LOOP && code[i + 3] == MANY && code[i + 4] == GREEDY && !references) code[i + 5] = loops++;
            if (op == LOOP || op == ROUNDS || op == ATOMIC || op == AHEAD || op == BEHIND) inside = i + code[i + lengthOf(op) - 1];
        }
        slots += 2 * groups;
        code = Arrays.copyOf(code, size);
    }

    private static int lengthOf(int op) {
        switch (op) {
            case ACCEPT:
            case ACCEPT_BEHIND:
            case BEGIN:
            case END:
            case GRAPHEME:
            case LAST_MATCH: return 1;
            case CLOSE:
            case AHEAD:
            case REFERENCE:
            case DOLLAR:
            case BOUNDARY: return 3;
            case REPEAT_SET:
            case BEHIND: return 5;
            case ROUNDS: return 6;
            case LOOP: return 7;
            default: return 2;
        }
    }

    /** Copies the pattern with a \ before each character between \Q and \E that could mean something. */
    private int unquoted(int[] points, int count) {
        int size = 0;
        boolean quoted = false, first = false;
        for (int i = 0; i < count; i++) {
            int c = points[i], next = i + 1 < count ? points[i + 1] : -1;
            if (c == '\\' && next == (quoted ? 'E' : 'Q')) {
                quoted = !quoted;
                first = quoted;
                i++;
            } else if (!quoted) {
                text[size++] = c;
                if (c == '\\' && next >= 0) text[size++] = points[++i];
            } else {
                if (c < 0x80 && !Character.isLetterOrDigit(c)) {
                    text[size++] = '\\';
                } else if (first && c >= '0' && c <= '9') {
                    // Not a part of an escape before the \Q.
                    text[size++] = '\\';
                    text[size++] = 'x';
                    text[size++] = '3';
                }
                text[size++] = c;
                first = false;
            }
        }
        return size;
    }

    private boolean has(int flag) {
        return (flags & flag) != 0;
    }

    private PatternSyntaxException error(String description) {
        return new PatternSyntaxException(description, pattern, at - 1);
    }

    private static UnsupportedOperationException unsupported(String what) {
        return new UnsupportedOperationException("zjar does not support " + what + " in a pattern");
    }

    // The characters of the pattern. With COMMENTS, all but `skip` pass over spaces and comments.

    private void pass() {
        if (!has(Pattern.COMMENTS)) return;
        for (;;) {
            while (text[at] == ' ' || text[at] >= '\t' && text[at] <= '\r') at++;
            if (text[at] != '#') return;
            while (at < length && !endsLine(text[at])) at++;
        }
    }

    private boolean endsLine(int c) {
        return has(Pattern.UNIX_LINES) ? c == '\n' : Ranges.contains(Ranges.LINE_ENDS, c);
    }

    private int peek() {
        pass();
        return text[at];
    }

    private int next() {
        at++;
        return peek();
    }

    private int read() {
        pass();
        return text[at++];
    }

    private int skip() {
        at += 2;
        return text[at - 1];
    }

    private void accept(int c, String otherwise) {
        if (read() != c) throw error(otherwise);
    }

    // The instructions.

    private void emit(int... words) {
        if (size + words.length > code.length) code = Arrays.copyOf(code, 2 * code.length + words.length);
        for (int word : words) code[size++] = word;
    }

    /** Puts an instruction before those that begin at `start`. */
    private void insert(int start, int... words) {
        int moved = size - start;
        emit(words);
        System.arraycopy(code, start, code, start + words.length, moved);
        for (int i = 0; i < words.length; i++) code[start + i] = words[i];
    }

    static boolean isWide(int[] set) {
        for (int i = set.length - 1; i > 0; i -= 2) {
            if (set[i] <= Character.MIN_SURROGATE) return false;
            if (set[i] > Character.MIN_SUPPLEMENTARY_CODE_POINT || set[i - 1] <= Character.MAX_SURROGATE) return true;
        }
        return false;
    }

    private int setNumber(int[] set) {
        if (isWide(set)) wide = true;
        for (int i = 0; i < setCount; i++) if (Arrays.equals(sets[i], set)) return i;
        if (setCount == sets.length) sets = Arrays.copyOf(sets, 2 * setCount);
        sets[setCount] = set;
        return setCount++;
    }

    private void emitSet(int[] set) {
        measure.add(1, 1);
        if (set.length == 2 && set[0] + 1 == set[1] && !Character.isSurrogate((char) set[0]) && set[0] < Character.MIN_SUPPLEMENTARY_CODE_POINT) emit(CHAR, set[0]);
        else emit(SET, setNumber(set));
    }

    private int[] single(int c) {
        return has(Pattern.CASE_INSENSITIVE) ? Ranges.single(c, has(Pattern.UNICODE_CASE)) : Ranges.of(c, c);
    }

    private void literal(int c) {
        emitSet(single(c));
    }

    // The parts of a pattern, each with those that are in it.

    private void choices() {
        Measure before = measure, all = null;
        int[] jumps = new int[4];
        int count = 0;
        for (;;) {
            int start = size;
            measure = new Measure();
            sequence();
            if (all == null) {
                if (peek() != '|') break;
                all = measure.count();
            } else {
                measure.count();
                all.least = Math.min(all.least, measure.least);
                all.greatest = Math.max(all.greatest, measure.greatest);
                all.bounded &= measure.bounded;
            }
            if (peek() != '|') break;
            next();
            emit(JUMP, 0);
            insert(start, SPLIT, size + 2 - start);
            if (count == jumps.length) jumps = Arrays.copyOf(jumps, 2 * count);
            jumps[count++] = size - 2;
        }
        for (int i = 0; i < count; i++) code[jumps[i] + 1] = size - jumps[i];
        if (all == null) before.add(measure);
        else before.choice(all.least, all.greatest, all.bounded);
        measure = before;
    }

    private void sequence() {
        int letters = 0;
        for (;;) {
            Measure before = measure;
            measure = new Measure();
            int start = size;
            boolean set = false, letter = false, narrow = !wide;
            int c = peek();
            switch (c) {
                case '(':
                    spelled(letters);
                    letters = 0;
                    // The end of a group counts what it has.
                    Measure inner = measure;
                    measure = before;
                    group(inner);
                    continue;
                case '[':
                    emitSet(set(true));
                    set = true;
                    break;
                case '\\':
                    letter = predefined(text[at + 1]) == null && (text[at + 1] | 0x20) != 'p';
                    set = escaped();
                    letter &= set && code[start] == SET;
                    break;
                case '^':
                    next();
                    if (has(Pattern.MULTILINE)) emit(CARET, has(Pattern.UNIX_LINES) ? 1 : 0);
                    else emit(BEGIN);
                    break;
                case '$':
                    next();
                    emit(DOLLAR, has(Pattern.MULTILINE) ? 1 : 0, has(Pattern.UNIX_LINES) ? 1 : 0);
                    break;
                case '.':
                    next();
                    emitSet(has(Pattern.DOTALL) ? Ranges.ALL : Ranges.not(has(Pattern.UNIX_LINES) ? Ranges.of('\n', '\n') : Ranges.LINE_ENDS));
                    // Java looks between the halves of a character for this one.
                    wide = !narrow;
                    set = true;
                    break;
                case '|':
                case ')':
                    spelled(letters);
                    measure = before;
                    return;
                case '?':
                case '*':
                case '+':
                    next();
                    throw error("Dangling meta character '" + (char) c + "'");
                case '{':
                    break;
                default:
                    if (c == 0 && at >= length) {
                        spelled(letters);
                        measure = before;
                        return;
                    }
                    next();
                    literal(c);
                    set = true;
                    letter = single(c).length > 2;
                    break;
            }
            Measure one = measure;
            measure = before;
            boolean repeated = quantifier();
            if (letter && !repeated) {
                letters++;
            } else {
                spelled(letters);
                letters = 0;
                if (letter) spelled(1);
            }
            if (!repeated) {
                measure.add(one);
            } else if (set) {
                int number = code[start] == SET ? code[start + 1] : setNumber(Ranges.of(code[start + 1], code[start + 1]));
                size = start;
                emit(REPEAT_SET, number, min, max, way);
                if (way == GREEDY && max == MANY) {
                    measure.star(min);
                } else {
                    counted(one);
                }
            } else {
                rounds(start, 0, one);
            }
        }
    }

    /** Notes a letter on its own, in any case: Java does not look between the halves of a character for it. */
    private void spelled(int letters) {
        if (letters == 1 && has(Pattern.CASE_INSENSITIVE) && has(Pattern.UNICODE_CASE)) wide = true;
    }

    // What `quantifier` read.
    private int min;
    private int max;
    private int way;
    private boolean optional;

    private boolean quantifier() {
        max = MANY;
        switch (peek()) {
            case '?':
                min = 0;
                max = 1;
                next();
                break;
            case '*':
                min = 0;
                next();
                break;
            case '+':
                min = 1;
                next();
                break;
            case '{':
                int c = skip();
                if (c < '0' || c > '9') throw error("Illegal repetition");
                at--;
                min = number();
                c = text[at - 1];
                if (c == ',') {
                    c = read();
                    if (c != '}') {
                        at--;
                        max = number();
                        c = text[at - 1];
                    }
                } else {
                    max = min;
                }
                if (c != '}') throw error("Unclosed counted closure");
                if (max < min) throw error("Illegal repetition range");
                break;
            default:
                return false;
        }
        optional = min == 0 && max == 1;
        way = GREEDY;
        int c = peek();
        if (c == '?' || c == '+') {
            way = c == '?' ? LAZY : POSSESSIVE;
            next();
        }
        return true;
    }

    /** Reads a number and the character after it. */
    private int number() {
        long number = 0;
        for (int c = read(); c >= '0' && c <= '9'; c = read()) {
            number = 10 * number + c - '0';
            if (number > MANY) throw error("Illegal repetition range");
        }
        return (int) number;
    }

    /** Counts what is repeated. */
    private void counted(Measure one) {
        if (optional) measure.optional(one);
        else measure.repeat(one, min, max);
    }

    /** Repeats what begins at `start`, each round on its own. */
    private void rounds(int start, int group, Measure one) {
        emit(ACCEPT);
        insert(start, ROUNDS, min, max, way, group, size + 6 - start);
        counted(one);
    }

    private void group(Measure inner) {
        int saved = flags, start = size, group = 0;
        Measure outer = measure;
        measure = inner;
        boolean alone = false;
        int c = next();
        if (c == '?') {
            c = skip();
            switch (c) {
                case ':':
                    begins &= size > 0;
                    choices();
                    break;
                case '=':
                case '!':
                    alone(AHEAD, c == '!' ? 1 : 0, 0);
                    alone = true;
                    break;
                case '>':
                    alone(ATOMIC, 0);
                    alone = true;
                    break;
                case '<':
                    c = read();
                    if (c != '=' && c != '!') {
                        String name = name(c);
                        if (groupOf(names, name) > 0) throw error("Named capturing group <" + name + "> is already defined");
                        group = newGroup(name);
                        begins &= size > 0;
                        choices();
                        break;
                    }
                    // Java goes back by whole characters only when there is one above U+FFFF from here on.
                    boolean pairs = false;
                    for (int i = at; i < length; i++) pairs |= text[i] >= Character.MIN_SUPPLEMENTARY_CODE_POINT || Character.isSurrogate((char) text[i]);
                    alone(BEHIND, (c == '!' ? 1 : 0) + (pairs ? 2 : 0), 0, 0, 0);
                    alone = true;
                    break;
                case '$':
                case '@':
                    throw error("Unknown group type");
                default:
                    at--;
                    readFlags();
                    c = read();
                    if (c == ')') {
                        measure = outer;
                        return;
                    }
                    if (c != ':') throw error("Unknown inline modifier");
                    begins &= size > 0;
                    choices();
                    break;
            }
        } else {
            group = newGroup(null);
            begins &= size > 0;
            choices();
        }
        accept(')', "Unclosed group");
        flags = saved;
        measure = outer;
        if (!quantifier()) {
            capture(start, group);
            measure.add(inner);
        } else if (alone || way == POSSESSIVE) {
            capture(start, group);
            rounds(start, 0, inner);
        } else if (optional) {
            capture(start, group);
            insert(start, way == GREEDY ? SPLIT : SPLIT_LATER, size + 2 - start);
            inner.count();
            measure.choice(0, Math.max(inner.greatest, 0), inner.bounded);
        } else if (inner.count().steady) {
            rounds(start, 2 * group, inner);
        } else {
            capture(start, group);
            loop(start);
        }
    }

    private void loop(int start) {
        insert(start, LOOP_BEGIN, slots, LOOP, slots, min, max, way, -1, size + 9 - start);
        emit(JUMP, start + 2 - size);
        slots += 2;
        measure.loop();
    }

    private int newGroup(String name) {
        if (groups == names.length) names = Arrays.copyOf(names, 2 * groups);
        names[groups] = name;
        return groups++;
    }

    private void capture(int start, int group) {
        if (group == 0) return;
        insert(start, OPEN, slots);
        emit(CLOSE, slots++, 2 * group);
    }

    static int groupOf(String[] names, String name) {
        for (int i = 1; i < names.length; i++) if (name.equals(names[i])) return i;
        return 0;
    }

    /** A part that runs on its own, after its instruction. */
    private void alone(int... words) {
        int start = size;
        emit(words);
        Measure inner = measure;
        measure = new Measure();
        choices();
        emit(words[0] == BEHIND ? ACCEPT_BEHIND : ACCEPT);
        code[start + words.length - 1] = size - start;
        if (words[0] == BEHIND) {
            if (!measure.count().bounded) throw error("Look-behind group does not have an obvious maximum length");
            code[start + 2] = measure.least;
            code[start + 3] = measure.greatest;
        }
        if (words[0] == ATOMIC) inner.atomic(measure);
        measure = inner;
    }

    private void readFlags() {
        boolean on = true;
        for (int c = peek();; c = next()) {
            int flag;
            switch (c) {
                case 'i': flag = Pattern.CASE_INSENSITIVE; break;
                case 'm': flag = Pattern.MULTILINE; break;
                case 's': flag = Pattern.DOTALL; break;
                case 'd': flag = Pattern.UNIX_LINES; break;
                case 'u': flag = Pattern.UNICODE_CASE; break;
                case 'c': flag = Pattern.CANON_EQ; break;
                case 'x': flag = Pattern.COMMENTS; break;
                case 'U': flag = Pattern.UNICODE_CHARACTER_CLASS | Pattern.UNICODE_CASE; break;
                case '-':
                    if (!on) return;
                    on = false;
                    continue;
                default: return;
            }
            if (on && flag == Pattern.CANON_EQ) canonical = true;
            flags = on ? flags | flag : flags & ~flag;
        }
    }

    private String name(int c) {
        if (!isLetter(c)) throw error("capturing group name does not start with a Latin letter");
        StringBuilder name = new StringBuilder();
        do name.append((char) c);
        while (isLetter(c = read()) || c >= '0' && c <= '9');
        if (c != '>') throw error("named capturing group is missing trailing '>'");
        return name.toString();
    }

    private static boolean isLetter(int c) {
        return (c | 0x20) >= 'a' && (c | 0x20) <= 'z';
    }

    /** What a \ begins outside a set. Whether it is one character of a set. */
    private boolean escaped() {
        int c = skip();
        switch (c) {
            case 'A':
                emit(BEGIN);
                return false;
            case 'G':
                emit(LAST_MATCH);
                return false;
            case 'Z':
                emit(DOLLAR, 0, has(Pattern.UNIX_LINES) ? 1 : 0);
                return false;
            case 'z':
                emit(END);
                return false;
            case 'b':
                if (peek() == '{' && text[at + 1] == 'g') {
                    at += 2;
                    if (read() != '}') throw error("Illegal/unsupported escape sequence");
                    throw unsupported("\\b{g}");
                }
                emit(BOUNDARY, 0, has(Pattern.UNICODE_CHARACTER_CLASS) ? 1 : 0);
                return false;
            case 'B':
                emit(BOUNDARY, 1, has(Pattern.UNICODE_CHARACTER_CLASS) ? 1 : 0);
                return false;
            case 'R':
                // \r\n, or one alone.
                emit(SPLIT, 8, CHAR, '\r', CHAR, '\n', JUMP, 4, SET, setNumber(Ranges.VERTICAL));
                measure.add(1, 2);
                return false;
            case 'X':
                // Java gives it no greatest length, so a look behind never finds one.
                emit(GRAPHEME);
                measure.add(1, 0);
                return false;
            case 'k':
                if (read() != '<') throw error("\\k is not followed by '<' for named capturing group");
                String name = name(read());
                int group = groupOf(names, name);
                if (group == 0) throw error("named capturing group <" + name + "> does not exist");
                reference(group);
                return false;
            case '1':
            case '2':
            case '3':
            case '4':
            case '5':
            case '6':
            case '7':
            case '8':
            case '9':
                int number = c - '0';
                // Another digit counts when there is such a group.
                for (int digit = peek(); digit >= '0' && digit <= '9' && 10 * number + digit - '0' < groups; digit = peek()) {
                    number = 10 * number + digit - '0';
                    read();
                }
                reference(number);
                return false;
            default:
                at -= 2;
                emitSet(escapedSet());
                return true;
        }
    }

    private void reference(int group) {
        references = true;
        measure.any();
        emit(REFERENCE, 2 * group, !has(Pattern.CASE_INSENSITIVE) ? 0 : has(Pattern.UNICODE_CASE) ? 2 : 1);
    }

    /** The characters that a \ and what follows it stand for. */
    private int[] escapedSet() {
        int c = text[at + 1];
        if (c == 'p' || c == 'P') {
            at++;
            boolean braces = next() == '{';
            if (!braces) at--;
            int[] set = family(braces);
            if (c != 'P') return set;
            wide = true;
            return Ranges.not(set);
        }
        int[] set = predefined(c);
        if (set == null) return single(escapedCharacter());
        at += 2;
        if (c < 'a' || has(Pattern.UNICODE_CHARACTER_CLASS) && c != 'h' && c != 'v') wide = true;
        return set;
    }

    /** The set of a letter after a \, or null. */
    private int[] predefined(int c) {
        boolean unicode = has(Pattern.UNICODE_CHARACTER_CLASS);
        switch (c) {
            case 'd': return unicode ? Ranges.all(Ranges.ANY_DIGIT) : Ranges.DIGIT;
            case 's': return unicode ? Ranges.all(Ranges.WHITE_SPACE) : Ranges.SPACE;
            case 'w': return unicode ? Ranges.all(Ranges.ANY_WORD) : Ranges.WORD;
            case 'h': return Ranges.HORIZONTAL;
            case 'v': return Ranges.VERTICAL;
            case 'D':
            case 'S':
            case 'W':
            case 'H':
            case 'V': return Ranges.not(predefined(c + 0x20));
            default: return null;
        }
    }

    /** The character that a \ and what follows it stand for. */
    private int escapedCharacter() {
        int c = skip();
        switch (c) {
            case 'a': return 7;
            case 'e': return 27;
            case 'f': return '\f';
            case 'n': return '\n';
            case 'r': return '\r';
            case 't': return '\t';
            case '0': return octal();
            case 'x': return hexadecimal();
            case 'u':
                int high = fourDigits();
                if (Character.isHighSurrogate((char) high)) {
                    int saved = at;
                    if (read() == '\\' && read() == 'u') {
                        int low = fourDigits();
                        if (Character.isLowSurrogate((char) low)) return Character.toCodePoint((char) high, (char) low);
                    }
                    at = saved;
                }
                return high;
            case 'c':
                if (at < length) return read() ^ 64;
                throw error("Illegal control escape sequence");
            case 'N':
                if (peek() != '{') {
                    at++;
                    throw error("Illegal character name escape sequence");
                }
                int first = ++at;
                while (at < length && text[at] != '}') at++;
                if (at == first && at == length) at++;
                if (at >= length) throw error("Unclosed character name escape sequence");
                String name = new String(text, first, at++ - first);
                int named = named(name);
                if (named == -2) throw unsupported("\\N{...}");
                if (named < 0) throw error("Unknown character name [" + name + "]");
                return named;
            default:
                if (isLetter(c) || c >= '1' && c <= '9') throw error("Illegal/unsupported escape sequence");
                return c;
        }
    }

    /** In a program without a text that has `\N`, -2 comes instead of this (src/program.zig). So it has no names. */
    private static int named(String name) {
        return CharacterNames.find(name);
    }

    private int octal() {
        int first = read();
        if (first < '0' || first > '7') throw error("Illegal octal escape sequence");
        int number = first - '0';
        for (int i = 0; i < (first <= '3' ? 2 : 1); i++) {
            int digit = read();
            if (digit < '0' || digit > '7') {
                at--;
                break;
            }
            number = 8 * number + digit - '0';
        }
        return number;
    }

    private static int digit(int c) {
        return c >= '0' && c <= '9' ? c - '0' : (c | 0x20) >= 'a' && (c | 0x20) <= 'f' ? (c | 0x20) - 'a' + 10 : -1;
    }

    private int hexadecimal() {
        int first = read();
        if (digit(first) >= 0) {
            int second = digit(read());
            if (second >= 0) return 16 * digit(first) + second;
        } else if (first == '{' && digit(peek()) >= 0) {
            int number = 0;
            for (int digit = digit(read()); digit >= 0; digit = digit(read())) {
                number = 16 * number + digit;
                if (number > Character.MAX_CODE_POINT) throw error("Hexadecimal codepoint is too big");
            }
            if (text[at - 1] != '}') throw error("Unclosed hexadecimal escape sequence");
            return number;
        }
        throw error("Illegal hexadecimal escape sequence");
    }

    private int fourDigits() {
        int number = 0;
        for (int i = 0; i < 4; i++) {
            int digit = digit(read());
            if (digit < 0) throw error("Illegal Unicode escape sequence");
            number = 16 * number + digit;
        }
        return number;
    }

    /** The characters with the property whose name follows. */
    private int[] family(boolean braces) {
        next();
        String name;
        if (braces) {
            int start = at;
            while (at < length && text[at] != '}') at++;
            at++;
            if (at > length) throw error("Unclosed character family");
            if (start + 1 >= at) throw error("Empty character family");
            name = new String(text, start, at - 1 - start);
        } else {
            name = new String(text, at, 1);
            read();
        }
        boolean before = wide;
        wide = true;
        int equals = name.indexOf('=');
        if (equals >= 0) {
            String value = name.substring(equals + 1);
            name = name.substring(0, equals).toLowerCase();
            int[] set = null;
            if (name.equals("sc") || name.equals("script")) set = CharacterGroups.script(value);
            else if (name.equals("blk") || name.equals("block")) set = CharacterGroups.block(value);
            else if (name.equals("gc") || name.equals("general_category")) set = property(value);
            if (set == null) throw error("Unknown Unicode property {name=<" + name + ">, value=<" + value + ">}");
            return set;
        }
        int[] set = null;
        if (name.startsWith("In")) {
            set = CharacterGroups.block(name.substring(2));
        } else if (name.startsWith("Is")) {
            String rest = name.substring(2);
            String property = rest.toUpperCase();
            set = Ranges.ofProperty(property.equals("TITLECASE") && has(Pattern.CASE_INSENSITIVE) ? "LOWERCASE" : property);
            if (set == null) set = Ranges.ofUnicodePosix(rest);
            set = anyCase(set);
            if (set == null) set = property(rest);
            if (set == null) set = CharacterGroups.script(rest);
        } else {
            if (has(Pattern.UNICODE_CHARACTER_CLASS)) set = anyCase(Ranges.ofUnicodePosix(name));
            if (set == null) {
                set = property(name);
                if (Ranges.ofPosix(name) != null || name.equals("L1")) wide = before;
            }
        }
        if (set == null) throw error("Unknown character property name {" + name + "}");
        return set;
    }

    private int[] property(String name) {
        if (name.equals("javaTitleCase") && has(Pattern.CASE_INSENSITIVE)) name = "javaLowerCase";
        int[] set = name.startsWith("java") ? Ranges.ofJava(name.substring(4)) : Ranges.ofPosix(name);
        if (set == null) set = Ranges.ofType(name);
        return anyCase(set);
    }

    /** With CASE_INSENSITIVE, all letters that have cases stand for those of one case. */
    private int[] anyCase(int[] set) {
        if (set == null || !has(Pattern.CASE_INSENSITIVE)) return set;
        if (Arrays.equals(set, Ranges.of('a', 'z')) || Arrays.equals(set, Ranges.of('A', 'Z'))) return Ranges.ofPosix("Alpha");
        for (String name : new String[] {"Ll", "Lu", "Lt"}) if (Arrays.equals(set, Ranges.ofType(name))) return Ranges.ofType("LC");
        int[] lower = Ranges.all(Ranges.LOWER), upper = Ranges.all(Ranges.UPPER);
        if (set == lower || set == upper || Arrays.equals(set, Ranges.all(Ranges.TITLE))) return Ranges.or(Ranges.or(lower, upper), Ranges.all(Ranges.TITLE));
        return set;
    }

    /** The characters between [ and ], or after && up to a ]. */
    private int[] set(boolean brackets) {
        // Java keeps the single characters up to U+00FF apart. After a && it leaves those before it in there, so that they
        // are back when there is one more after that.
        int[] all = null, low = null;
        boolean not = false;
        int c = brackets ? next() : peek();
        if (brackets && c == '^' && text[at - 1] == '[') {
            not = true;
            wide = true;
            c = next();
        }
        for (;; c = peek()) {
            if (c == '[') {
                all = union(all, set(true));
            } else if (c == '&' && next() == '&') {
                next();
                int[] right = null;
                for (c = peek(); c != ']' && c != '&'; c = peek()) {
                    right = union(right, set(c == '['));
                }
                if (all == null) {
                    if (right == null) throw error("Bad class syntax");
                    all = right;
                } else if (right != null) {
                    all = Ranges.and(all, right);
                }
            } else if (c == 0 && at >= length) {
                throw error("Unclosed character class");
            } else if (c == ']' && all != null) {
                if (brackets) next();
                return not ? Ranges.not(all) : all;
            } else {
                // Java then goes one place back, so with spaces after the & not to it but to what is after them.
                if (c == '&') at--;
                one = false;
                int[] more = range();
                // The last number is where the set ends.
                if (one && more[more.length - 1] <= 0x100) {
                    low = union(low, more);
                    more = low;
                } else if (one && has(Pattern.CASE_INSENSITIVE) && has(Pattern.UNICODE_CASE)) {
                    wide = true;
                }
                all = union(all, more);
            }
        }
    }

    private static int[] union(int[] a, int[] b) {
        return a == null ? b : Ranges.or(a, b);
    }

    /** Whether `range` found one character. */
    private boolean one;

    /** One character, a range of them, or what a \ stands for. */
    private int[] range() {
        int from = peek();
        if (from == '\\') {
            int kind = text[at + 1];
            boolean begins = text[at + 2] == '-';
            if (kind == 'v' && begins) {
                at += 2;
                from = 0x0B;
            } else if (kind == 'p' || kind == 'P' || predefined(kind) != null) {
                return escapedSet();
            } else {
                from = escapedCharacter();
            }
        } else {
            next();
        }
        if (peek() == '-') {
            int end = text[at + 1];
            if (end != '[' && end != ']') {
                next();
                int to = peek();
                if (to != '\\') {
                    next();
                } else if (text[at + 1] == 'v') {
                    at += 2;
                    to = 0x0B;
                } else if (predefined(text[at + 1]) != null) {
                    at += 2;
                    to = -1;
                } else {
                    to = escapedCharacter();
                }
                if (to < from) throw error("Illegal character range");
                if (!has(Pattern.CASE_INSENSITIVE)) return Ranges.of(from, to);
                wide = true;
                return Ranges.range(from, to, has(Pattern.UNICODE_CASE));
            }
        }
        one = true;
        return single(from);
    }
}
