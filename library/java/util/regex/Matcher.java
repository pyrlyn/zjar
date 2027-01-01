package java.util.regex;

import java.util.Arrays;
import java.util.ConcurrentModificationException;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import sun.text.CharacterGroups;

public final class Matcher implements MatchResult {
    private Pattern pattern;
    private CharSequence text;
    /** The same text when it is a String. A call of its charAt is faster. */
    private String string;
    /** The region, and where a look ahead ends and one behind begins. */
    private int from;
    private int to;
    private boolean anchoring = true;
    private boolean transparent;
    /**
     * The last match, with -1 as its begin when there is none, and the end of the one before. While a search goes on, and
     * after one that found nothing, `last` is where the last `run` that found something ended, as in Java.
     */
    private int first = -1;
    private int last;
    private int before = -1;
    private int appended;
    private boolean hitEnd;
    private boolean requireEnd;
    private int changes;

    /** The begins and the ends of the groups, then what `Compiler` needs. */
    private int[] slots;
    /**
     * What to go back to, in threes. ~slot and its value; or an instruction, a place in the text and -1; or an instruction
     * that repeats, the place it is at, and the least place or the number of rounds.
     */
    private int[] stack = new int[48];
    private int top;
    /** The bits of the loops and places where a round failed, and which words are not 0. */
    private int[] failed;
    private int[] failedWords;
    private int failedCount;
    /** Whether a match has to end at the end of the region. */
    private boolean whole;

    Matcher(Pattern pattern, CharSequence text) {
        this.pattern = pattern;
        this.text = text;
        string = text instanceof String ? (String) text : null;
        slots = new int[pattern.slots];
        reset();
    }

    public Pattern pattern() {
        return pattern;
    }

    public MatchResult toMatchResult() {
        return new ImmutableMatchResult(first, last, groupCount(), Arrays.copyOf(slots, 2 * pattern.groups), text.toString());
    }

    private static final class ImmutableMatchResult implements MatchResult {
        private final int first;
        private final int last;
        private final int groupCount;
        private final int[] groups;
        private final String text;

        ImmutableMatchResult(int first, int last, int groupCount, int[] groups, String text) {
            this.first = first;
            this.last = last;
            this.groupCount = groupCount;
            this.groups = groups;
            this.text = text;
        }

        private void check() {
            if (first < 0) throw new IllegalStateException("No match found");
        }

        private int slot(int group) {
            check();
            if (group < 0 || group > groupCount) throw new IndexOutOfBoundsException("No group " + group);
            return 2 * group;
        }

        public int start() {
            check();
            return first;
        }

        public int start(int group) {
            return groups[slot(group)];
        }

        public int end() {
            check();
            return last;
        }

        public int end(int group) {
            return groups[slot(group) + 1];
        }

        public int groupCount() {
            return groupCount;
        }

        public String group() {
            check();
            return group(0);
        }

        public String group(int group) {
            int slot = slot(group);
            return groups[slot] < 0 ? null : text.substring(groups[slot], groups[slot + 1]);
        }
    }

    public Matcher usePattern(Pattern newPattern) {
        if (newPattern == null) throw new IllegalArgumentException("Pattern cannot be null");
        pattern = newPattern;
        slots = new int[newPattern.slots];
        Arrays.fill(slots, -1);
        failed = null;
        failedCount = 0;
        changes++;
        return this;
    }

    public Matcher reset() {
        first = -1;
        last = 0;
        before = -1;
        appended = 0;
        from = 0;
        to = text.length();
        Arrays.fill(slots, -1);
        failed = null;
        failedCount = 0;
        changes++;
        return this;
    }

    public Matcher reset(CharSequence input) {
        text = input;
        string = input instanceof String ? (String) input : null;
        return reset();
    }

    private void found() {
        if (first < 0) throw new IllegalStateException("No match available");
    }

    private int slot(int group) {
        if (group < 0 || group > groupCount()) throw new IndexOutOfBoundsException("No group " + group);
        return 2 * group;
    }

    private int slot(String name) {
        Objects.requireNonNull(name, "Group name");
        if (first < 0) throw new IllegalStateException("No match found");
        int group = Compiler.groupOf(pattern.names, name);
        if (group == 0) throw new IllegalArgumentException("No group with name <" + name + ">");
        return 2 * group;
    }

    public int start() {
        found();
        return first;
    }

    public int start(int group) {
        found();
        return slots[slot(group)];
    }

    public int start(String name) {
        return slots[slot(name)];
    }

    public int end() {
        found();
        return last;
    }

    public int end(int group) {
        found();
        return slots[slot(group) + 1];
    }

    public int end(String name) {
        return slots[slot(name) + 1];
    }

    public String group() {
        return group(0);
    }

    public String group(int group) {
        if (first < 0) throw new IllegalStateException("No match found");
        return part(slot(group));
    }

    public String group(String name) {
        return part(slot(name));
    }

    private String part(int slot) {
        return slots[slot] < 0 || slots[slot + 1] < 0 ? null : text.subSequence(slots[slot], slots[slot + 1]).toString();
    }

    public int groupCount() {
        return pattern.groups - 1;
    }

    public boolean matches() {
        whole = true;
        boolean found = match(from);
        whole = false;
        return found;
    }

    public boolean find() {
        int start = last == first ? last + 1 : last;
        if (start < from) start = from;
        if (start > to) {
            Arrays.fill(slots, -1);
            first = -1;
            changes++;
            return false;
        }
        return search(start);
    }

    public boolean find(int start) {
        if (start < 0 || start > text.length()) throw new IndexOutOfBoundsException("Illegal start index");
        reset();
        return search(start);
    }

    public boolean lookingAt() {
        return match(from);
    }

    public static String quoteReplacement(String s) {
        if (s.indexOf('\\') < 0 && s.indexOf('$') < 0) return s;
        return s.replace("\\", "\\\\").replace("$", "\\$");
    }

    private static boolean isLetter(char c) {
        return (c | 0x20) >= 'a' && (c | 0x20) <= 'z';
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    /** The replacement with what the groups matched. */
    private String expanded(String replacement) {
        StringBuilder result = new StringBuilder();
        int at = 0;
        while (at < replacement.length()) {
            char c = replacement.charAt(at++);
            if (c == '\\') {
                if (at == replacement.length()) throw new IllegalArgumentException("character to be escaped is missing");
                result.append(replacement.charAt(at++));
                continue;
            }
            if (c != '$') {
                result.append(c);
                continue;
            }
            if (at == replacement.length()) throw new IllegalArgumentException("Illegal group reference: group index is missing");
            c = replacement.charAt(at++);
            int slot;
            if (c == '{') {
                int begin = at;
                while (at < replacement.length() && (isLetter(replacement.charAt(at)) || isDigit(replacement.charAt(at)))) at++;
                if (at == begin) throw new IllegalArgumentException("named capturing group has 0 length name");
                if (at == replacement.length() || replacement.charAt(at) != '}') throw new IllegalArgumentException("named capturing group is missing trailing '}'");
                String name = replacement.substring(begin, at++);
                if (isDigit(name.charAt(0))) throw new IllegalArgumentException("capturing group name {" + name + "} starts with digit character");
                slot = 2 * Compiler.groupOf(pattern.names, name);
                if (slot == 0) throw new IllegalArgumentException("No group with name {" + name + "}");
            } else {
                if (!isDigit(c)) throw new IllegalArgumentException("Illegal group reference");
                int group = c - '0';
                slot = slot(group);
                // Another digit counts when there is such a group.
                while (at < replacement.length() && isDigit(replacement.charAt(at)) && 10 * group + replacement.charAt(at) - '0' <= groupCount()) {
                    group = 10 * group + replacement.charAt(at++) - '0';
                }
                slot = 2 * group;
            }
            if (slots[slot] >= 0 && slots[slot + 1] >= 0) result.append(text, slots[slot], slots[slot + 1]);
        }
        return result.toString();
    }

    public Matcher appendReplacement(StringBuffer sb, String replacement) {
        found();
        String result = expanded(replacement);
        sb.append(text, appended, first).append(result);
        appended = last;
        changes++;
        return this;
    }

    public Matcher appendReplacement(StringBuilder sb, String replacement) {
        found();
        String result = expanded(replacement);
        sb.append(text, appended, first).append(result);
        appended = last;
        changes++;
        return this;
    }

    public StringBuffer appendTail(StringBuffer sb) {
        return sb.append(text, appended, text.length());
    }

    public StringBuilder appendTail(StringBuilder sb) {
        return sb.append(text, appended, text.length());
    }

    public String replaceAll(String replacement) {
        reset();
        if (!find()) return text.toString();
        StringBuilder result = new StringBuilder();
        do appendReplacement(result, replacement);
        while (find());
        return appendTail(result).toString();
    }

    public String replaceAll(Function<MatchResult, String> replacer) {
        Objects.requireNonNull(replacer);
        reset();
        if (!find()) return text.toString();
        StringBuilder result = new StringBuilder();
        do appendReplacement(result, applied(replacer));
        while (find());
        return appendTail(result).toString();
    }

    private String applied(Function<MatchResult, String> replacer) {
        int expected = changes;
        String replacement = replacer.apply(this);
        if (expected != changes) throw new ConcurrentModificationException();
        return replacement;
    }

    public Stream<MatchResult> results() {
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(new Results(this), Spliterator.ORDERED | Spliterator.NONNULL), false);
    }

    private static final class Results implements Iterator<MatchResult> {
        private final Matcher matcher;
        /** The changes of the matcher after the last look, or -1. */
        private int expected = -1;
        private boolean found;
        private boolean looked;

        Results(Matcher matcher) {
            this.matcher = matcher;
        }

        public boolean hasNext() {
            if (expected >= 0 && expected != matcher.changes) throw new ConcurrentModificationException();
            if (!looked) {
                found = matcher.find();
                looked = true;
                expected = matcher.changes;
            }
            return found;
        }

        public MatchResult next() {
            if (!hasNext()) throw new NoSuchElementException();
            looked = false;
            return matcher.toMatchResult();
        }
    }

    public String replaceFirst(String replacement) {
        if (replacement == null) throw new NullPointerException("replacement");
        reset();
        if (!find()) return text.toString();
        StringBuilder result = new StringBuilder();
        appendReplacement(result, replacement);
        return appendTail(result).toString();
    }

    public String replaceFirst(Function<MatchResult, String> replacer) {
        Objects.requireNonNull(replacer);
        reset();
        if (!find()) return text.toString();
        StringBuilder result = new StringBuilder();
        appendReplacement(result, applied(replacer));
        return appendTail(result).toString();
    }

    public Matcher region(int start, int end) {
        if (start < 0 || start > text.length()) throw new IndexOutOfBoundsException("start");
        if (end < 0 || end > text.length()) throw new IndexOutOfBoundsException("end");
        if (start > end) throw new IndexOutOfBoundsException("start > end");
        reset();
        from = start;
        to = end;
        return this;
    }

    public int regionStart() {
        return from;
    }

    public int regionEnd() {
        return to;
    }

    public boolean hasTransparentBounds() {
        return transparent;
    }

    public Matcher useTransparentBounds(boolean b) {
        transparent = b;
        return this;
    }

    public boolean hasAnchoringBounds() {
        return anchoring;
    }

    public Matcher useAnchoringBounds(boolean b) {
        anchoring = b;
        return this;
    }

    public String toString() {
        StringBuilder result = new StringBuilder("java.util.regex.Matcher[pattern=").append(pattern).append(" region=").append(from).append(',').append(to).append(" lastmatch=");
        if (first >= 0 && group() != null) result.append(group());
        return result.append(']').toString();
    }

    public boolean hitEnd() {
        return hitEnd;
    }

    public boolean requireEnd() {
        return requireEnd;
    }

    // The search. A match goes through the instructions of the pattern and keeps on the stack where else it can go on.

    private void prepare() {
        hitEnd = false;
        requireEnd = false;
        counted = false;
        if (before < 0) before = from;
        Arrays.fill(slots, -1);
        while (failedCount > 0) failed[failedWords[--failedCount]] = 0;
        top = 0;
    }

    /** Whether `recount` has something to do. */
    private boolean counted;

    private boolean match(int start) {
        prepare();
        return end(start, run(0, start));
    }

    private boolean search(int start) {
        prepare();
        boolean found = false;
        if (pattern.begins) return end(start, run(0, start));
        int end = to - pattern.least;
        while (start <= end) {
            // The last place may be half of a character, which `run` looks at in another way.
            boolean can = pattern.firstUnit >= 0 ? start >= to || unit(start) == pattern.firstUnit : pattern.firstSet < 0 || start >= to - 1 || step(pattern.firstSet, start) >= 0;
            if (can && run(0, start)) return end(start, true);
            start++;
            // Not between the halves of a character.
            if (pattern.wide && start < text.length() && Character.isLowSurrogate(unit(start)) && Character.isHighSurrogate(unit(start - 1))) start++;
        }
        hitEnd = true;
        return end(start, false);
    }

    private boolean end(int start, boolean found) {
        first = found ? start : -1;
        if (found) {
            slots[0] = start;
            slots[1] = last;
        }
        before = last;
        changes++;
        return found;
    }

    /** Where the look behind began. */
    private int behindEnd;

    private void push(int what, int place, int more) {
        int[] stack = this.stack;
        int top = this.top;
        if (top == stack.length) this.stack = stack = Arrays.copyOf(stack, 2 * top);
        stack[top] = what;
        stack[top + 1] = place;
        stack[top + 2] = more;
        this.top = top + 3;
    }

    private void set(int slot, int value) {
        push(~slot, slots[slot], 0);
        slots[slot] = value;
    }

    private char unit(int at) {
        return string != null ? string.charAt(at) : text.charAt(at);
    }

    /** The place after as many characters below U+0080 of a set as there are, but not more than `most`. */
    private int skip(int number, int at, int most) {
        String string = this.string;
        if (string == null) return at;
        int[] low = pattern.low;
        int end = most < to - at ? at + most : to;
        for (; at < end; at++) {
            int c = string.charAt(at);
            if (c >= 0x80 || (low[4 * number + (c >> 5)] >> c & 1) == 0) break;
        }
        return at;
    }

    /** The place after one character of a set, or -1. */
    private int step(int number, int at) {
        if (at >= to) {
            hitEnd = true;
            return -1;
        }
        int c = unit(at++);
        if (c < 0x80) return (pattern.low[4 * number + (c >> 5)] >> c & 1) != 0 ? at : -1;
        int[] set = pattern.sets[number];
        if (Character.isHighSurrogate((char) c) && at < text.length() && Character.isLowSurrogate(unit(at))) {
            if (at < to) {
                c = Character.toCodePoint((char) c, unit(at++));
            } else if (Compiler.isWide(set)) {
                hitEnd = true;
                return -1;
            }
        }
        return Ranges.contains(set, c) ? at : -1;
    }

    /** The place before the character that ends here. */
    private int back(int at) {
        return at > 1 && Character.isLowSurrogate(unit(at - 1)) && Character.isHighSurrogate(unit(at - 2)) ? at - 2 : at - 1;
    }

    /** Whether a round of a loop failed here before; notes it when `now` is given. */
    private boolean failed(int loop, int at, boolean now) {
        int bit = at * pattern.loops + loop;
        if (failed == null) {
            if (!now) return false;
            failed = new int[(text.length() + 1) * pattern.loops / 32 + 1];
            failedWords = new int[8];
        }
        int word = failed[bit >> 5];
        if (now && (word >> bit & 1) == 0) {
            if (word == 0) {
                if (failedCount == failedWords.length) failedWords = Arrays.copyOf(failedWords, 2 * failedCount);
                failedWords[failedCount++] = bit >> 5;
            }
            failed[bit >> 5] = word | 1 << bit;
        }
        return (word >> bit & 1) != 0;
    }

    /** Runs the instructions from here to an ACCEPT. What they pushed is not on the stack after that. */
    private boolean run(int pc, int at) {
        int[] code = pattern.code;
        int base = top;
        for (;;) {
            boolean goes = true;
            int next;
            switch (code[pc]) {
                case Compiler.ACCEPT:
                case Compiler.ACCEPT_BEHIND:
                    if (code[pc] == Compiler.ACCEPT ? whole && pc == code.length - 1 && at != to : at != behindEnd) {
                        goes = false;
                        break;
                    }
                    if (counted) recount(base);
                    top = base;
                    last = at;
                    return true;
                case Compiler.CHAR:
                    if (at >= to) {
                        hitEnd = true;
                        goes = false;
                    } else if (unit(at) == code[pc + 1]) {
                        at++;
                        pc += 2;
                    } else {
                        goes = false;
                    }
                    break;
                case Compiler.SET:
                    at = step(code[pc + 1], at);
                    goes = at >= 0;
                    pc += 2;
                    break;
                case Compiler.REPEAT_SET:
                    int count = 0, least = at;
                    int most = code[pc + 4] == Compiler.LAZY ? code[pc + 2] : code[pc + 3];
                    next = skip(code[pc + 1], at, most);
                    count = next - at;
                    if (count >= code[pc + 2]) least = at + code[pc + 2];
                    at = next;
                    while (count < most) {
                        next = step(code[pc + 1], at);
                        if (next < 0) {
                            // This one takes half of a character when the other half is after the end.
                            if (most != Compiler.MANY || code[pc + 4] != Compiler.GREEDY || at != to - 1 || !Ranges.contains(pattern.sets[code[pc + 1]], unit(at))) break;
                            next = to;
                        }
                        at = next;
                        if (++count == code[pc + 2]) least = at;
                    }
                    if (count < code[pc + 2]) goes = false;
                    else if (code[pc + 4] == Compiler.LAZY) push(pc, at, count);
                    else if (code[pc + 4] == Compiler.GREEDY && at > least) push(pc, at, least);
                    pc += 5;
                    break;
                case Compiler.SPLIT:
                    push(pc + code[pc + 1], at, -1);
                    pc += 2;
                    break;
                case Compiler.SPLIT_LATER:
                    push(pc + 2, at, -1);
                    pc += code[pc + 1];
                    break;
                case Compiler.JUMP:
                    pc += code[pc + 1];
                    break;
                case Compiler.OPEN:
                    set(code[pc + 1], at);
                    pc += 2;
                    break;
                case Compiler.CLOSE:
                    int group = code[pc + 2];
                    set(group, slots[code[pc + 1]]);
                    set(group + 1, at);
                    pc += 3;
                    break;
                case Compiler.LOOP_BEGIN:
                    set(code[pc + 1], 0);
                    set(code[pc + 1] + 1, -1);
                    pc += 2;
                    break;
                case Compiler.LOOP:
                    int slot = code[pc + 1];
                    if (at > slots[slot + 1] && slots[slot] < code[pc + 2]) {
                        pc = round(pc, at);
                    } else if (at > slots[slot + 1] && slots[slot] < code[pc + 3]) {
                        if (code[pc + 4] == Compiler.LAZY) {
                            push(pc, at, 0);
                            pc += code[pc + 6];
                        } else if (code[pc + 5] >= 0 && failed(code[pc + 5], at, false)) {
                            pc += code[pc + 6];
                        } else {
                            push(pc, at, 0);
                            pc = round(pc, at);
                        }
                    } else {
                        pc += code[pc + 6];
                    }
                    break;
                case Compiler.ROUNDS:
                    at = rounds(pc, at);
                    goes = at >= 0;
                    pc += code[pc + 5];
                    break;
                case Compiler.ATOMIC:
                    goes = run(pc + 2, at);
                    at = last;
                    pc += code[pc + 1];
                    break;
                case Compiler.AHEAD:
                    goes = ahead(pc, at);
                    pc += code[pc + 2];
                    break;
                case Compiler.BEHIND:
                    goes = behind(pc, at);
                    pc += code[pc + 4];
                    break;
                case Compiler.GRAPHEME:
                    if (at < to) {
                        at = CharacterGroups.graphemeEnd(text, at, to);
                        pc++;
                    } else {
                        hitEnd = true;
                        goes = false;
                    }
                    break;
                case Compiler.REFERENCE:
                    at = again(code[pc + 1], code[pc + 2], at);
                    goes = at >= 0;
                    pc += 3;
                    break;
                case Compiler.BEGIN:
                    goes = at == (anchoring ? from : 0);
                    pc++;
                    break;
                case Compiler.END:
                    goes = at == (anchoring ? to : text.length());
                    if (goes) hitEnd = true;
                    pc++;
                    break;
                case Compiler.DOLLAR:
                    goes = endsLine(at, code[pc + 1] != 0, code[pc + 2] != 0);
                    pc += 3;
                    break;
                case Compiler.CARET:
                    goes = beginsLine(at, code[pc + 1] != 0);
                    pc += 2;
                    break;
                case Compiler.LAST_MATCH:
                    goes = at == before;
                    pc++;
                    break;
                default:
                    goes = boundary(at, code[pc + 2] != 0) != (code[pc + 1] != 0);
                    pc += 3;
                    break;
            }
            while (!goes) {
                if (top == base) return false;
                top -= 3;
                int[] stack = this.stack;
                int what = stack[top], more = stack[top + 2];
                at = stack[top + 1];
                if (what < 0) {
                    slots[~what] = at;
                    continue;
                }
                goes = true;
                pc = what;
                if (more < 0) continue;
                switch (code[pc]) {
                    case Compiler.REPEAT_SET:
                        if (code[pc + 4] == Compiler.GREEDY) {
                            // It may have begun in the middle of a character.
                            at = Math.max(back(at), more);
                            if (at > more) push(pc, at, more);
                        } else {
                            if (more < code[pc + 3]) at = step(code[pc + 1], at);
                            else at = -1;
                            goes = at >= 0;
                            if (goes) push(pc, at, more + 1);
                        }
                        pc += 5;
                        break;
                    case Compiler.LOOP:
                        if (code[pc + 4] == Compiler.LAZY) {
                            pc = round(pc, at);
                        } else {
                            if (code[pc + 5] >= 0) failed(code[pc + 5], at, true);
                            pc += code[pc + 6];
                        }
                        break;
                    default:
                        if (code[pc + 3] == Compiler.GREEDY) {
                            // What `recount` reads.
                            goes = false;
                            break;
                        }
                        // Another round of a lazy ROUNDS.
                        goes = more < code[pc + 2] && run(pc + 6, at);
                        next = last;
                        // An empty round ends it, but Java goes on after the only one of a ??.
                        goes = goes && (next != at || code[pc + 2] == 1);
                        if (goes) {
                            grouped(code[pc + 4], at, next);
                            at = next;
                            push(pc, at, more + 1);
                        }
                        pc += code[pc + 5];
                        break;
                }
            }
        }
    }

    /** Begins a round of a loop. */
    private int round(int pc, int at) {
        int slot = pattern.code[pc + 1];
        set(slot, slots[slot] + 1);
        set(slot + 1, at);
        return pc + 7;
    }

    private void grouped(int group, int begin, int end) {
        if (group == 0) return;
        set(group, begin);
        set(group + 1, end);
    }

    /** Repeats a part of which each round runs on its own. The place after it, or -1. */
    private int rounds(int pc, int at) {
        int[] code = pattern.code;
        int min = code[pc + 1], max = code[pc + 2], way = code[pc + 3], after = pc + code[pc + 5];
        int count = 0;
        for (; count < min; count++) {
            if (!run(pc + 6, at)) return -1;
            grouped(code[pc + 4], at, last);
            at = last;
        }
        if (way == Compiler.LAZY) {
            push(pc, at, count);
            return at;
        }
        boolean counts = way == Compiler.GREEDY && code[pc + 4] != 0;
        if (counts) {
            counted = true;
            push(pc, -1, 0);
        }
        for (; count < max; count++) {
            if (way == Compiler.GREEDY) push(after, at, -1);
            if (!run(pc + 6, at)) {
                if (way == Compiler.GREEDY) top -= 3;
                return at;
            }
            if (last == at) {
                // The same place again, which Java only tries for a ?.
                if (way == Compiler.GREEDY && max != 1) top -= 3;
                return at;
            }
            grouped(code[pc + 4], at, last);
            if (counts) push(pc, at, last);
            at = last;
        }
        return at;
    }

    /**
     * Gives the group of a greedy ROUNDS its last round once more. Java does so when what follows has matched, so the first
     * ROUNDS of a group that took more than it had to has the last word.
     */
    private void recount(int base) {
        boolean done = false;
        for (int i = top - 3; i >= base; i -= 3) {
            int pc = stack[i];
            if (pc < 0 || stack[i + 2] < 0 || pattern.code[pc] != Compiler.ROUNDS || pattern.code[pc + 3] != Compiler.GREEDY) continue;
            if (stack[i + 1] < 0) {
                done = false;
            } else if (!done) {
                slots[pattern.code[pc + 4]] = stack[i + 1];
                slots[pattern.code[pc + 4] + 1] = stack[i + 2];
                done = true;
            }
        }
    }

    private boolean ahead(int pc, int at) {
        boolean not = pattern.code[pc + 1] != 0;
        int end = to;
        if (transparent) to = text.length();
        if (not && at >= to) requireEnd = true;
        boolean found = run(pc + 3, at);
        to = end;
        return found != not;
    }

    private boolean behind(int pc, int at) {
        int kind = pattern.code[pc + 1], least = pattern.code[pc + 2], greatest = pattern.code[pc + 3];
        boolean pairs = kind > 1;
        int begin = from, end = behindEnd;
        if (transparent) from = 0;
        behindEnd = at;
        // The first and the last place to try. The greatest length is below 0 after an overflow.
        int start = at, lowest = at;
        if (pairs) {
            for (int i = 0; i < least && start > 0; i++) start = back(start);
            for (int i = 0; i < greatest && lowest > from; i++) lowest = back(lowest);
            if (greatest < 0 && greatest != Integer.MIN_VALUE) {
                int next = at;
                for (int i = greatest; i < 0 && next < text.length(); i++) next += Character.charCount(Character.codePointAt(text, next));
                lowest = at - (next - at);
            }
        } else {
            start -= least;
            lowest -= greatest;
        }
        if (lowest < from) lowest = from;
        boolean found = false;
        while (start >= lowest && !found) {
            found = run(pc + 5, start);
            start = pairs && start > lowest ? back(start) : start - 1;
        }
        from = begin;
        behindEnd = end;
        return found != ((kind & 1) != 0);
    }

    /** The place after the same text as a group has, or -1. */
    private int again(int slot, int way, int at) {
        if (slot >= 2 * pattern.groups || slots[slot] < 0) return -1;
        int begin = slots[slot], length = slots[slot + 1] - begin;
        if (at + length > to) {
            hitEnd = true;
            return -1;
        }
        for (int i = 0; i < length; i++) {
            int a = unit(begin + i), b = unit(at + i);
            if (a == b) continue;
            if (way == 0) return -1;
            if (way == 1) {
                if ((a ^ b) != 0x20 || a >= 0x80 || !isLetter((char) a)) return -1;
            } else {
                a = Character.codePointAt(text, begin + i);
                b = Character.codePointAt(text, at + i);
                if (Ranges.folded(a) != Ranges.folded(b)) return -1;
                if (a >= Character.MIN_SUPPLEMENTARY_CODE_POINT) i++;
            }
        }
        return at + length;
    }

    private boolean endsLine(int at, boolean lines, boolean unix) {
        int end = anchoring ? to : text.length();
        if (at < end) {
            char c = unit(at);
            boolean ends = c == '\n' || !unix && Ranges.contains(Ranges.LINE_ENDS, c);
            // Not between \r and \n.
            if (!ends || !unix && c == '\n' && at > 0 && unit(at - 1) == '\r') return false;
            if (lines) return true;
            int after = !unix && c == '\r' && at + 1 < end && unit(at + 1) == '\n' ? at + 2 : at + 1;
            if (after != end) return false;
        }
        hitEnd = true;
        requireEnd = true;
        return true;
    }

    private boolean beginsLine(int at, boolean unix) {
        int begin = anchoring ? from : 0, end = anchoring ? to : text.length();
        if (at == end) {
            hitEnd = true;
            return false;
        }
        if (at <= begin) return true;
        char c = unit(at - 1);
        if (c == '\n') return true;
        return !unix && Ranges.contains(Ranges.LINE_ENDS, c) && !(c == '\r' && unit(at) == '\n');
    }

    private boolean boundary(int at, boolean unicode) {
        int begin = transparent ? 0 : from, end = transparent ? text.length() : to;
        boolean before = at > begin && inWord(back(at), begin, unicode);
        if (at < end) return inWord(at, begin, unicode) != before;
        hitEnd = true;
        requireEnd = true;
        return before;
    }

    private boolean inWord(int at, int begin, boolean unicode) {
        int c = Character.codePointAt(text, at);
        if (unicode ? Ranges.contains(Ranges.all(Ranges.ANY_WORD), c) : c == '_' || Character.isLetterOrDigit(c)) return true;
        // A mark is in a word when the letter before it is.
        while (Character.getType(c) == Character.NON_SPACING_MARK) {
            if (at <= begin) return false;
            c = Character.codePointAt(text, --at);
            if (Character.isLetterOrDigit(c)) return true;
        }
        return false;
    }
}
