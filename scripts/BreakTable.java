import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;
import java.util.stream.IntStream;

/**
 * Prints library/sun/text/BreakTable.java: where BreakIterator ends a character, a word, a line and a sentence, from what the iterators
 * of the Java that runs this answer.
 *
 * An iterator is a machine that reads the text from the last break on. The script first finds which characters are the same for it, then
 * the states of the machine: two beginnings of a text lead to the same state if nothing that can follow tells them apart. At last it
 * compares the machine with the iterator for random texts.
 *
 * <p>java scripts/BreakTable.java
 */
public class BreakTable {
    private static final int CHARACTERS = Character.MAX_CODE_POINT + 1;
    /** What a transition says instead of the next state: that the part ends, and at which place. */
    private static final int ENDS = 0x80;

    private final int kind;
    private final Random random = new Random(17);
    /** The class of each character, and one character of each class. */
    private int[] classes = new int[CHARACTERS];
    private List<Integer> members = new ArrayList<>();
    /** What the texts to try are made of: these, and one of each class. */
    private static final int[] SOME = {
        'a', '1', ' ', '.', '\n', '\r', 0x301, 0x3042, 0x30AB, 0x4E00, '$', '(', ')', ',', '\'', 0x1100, 0x1161, 0x11A8, 0xAC00, 'A', 0x3002, 0x2029, '-', 0x964, 0, 0xAD
    };
    private final List<List<int[]>> next = new ArrayList<>();

    private BreakTable(int kind) {
        this.kind = kind;
    }

    private BreakIterator iterator() {
        return switch (kind) {
            case 0 -> BreakIterator.getCharacterInstance(Locale.ROOT);
            case 1 -> BreakIterator.getWordInstance(Locale.ROOT);
            case 2 -> BreakIterator.getLineInstance(Locale.ROOT);
            default -> BreakIterator.getSentenceInstance(Locale.ROOT);
        };
    }

    private String text(int length) {
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < length; i++) {
            int which = random.nextInt(SOME.length + members.size());
            all.appendCodePoint(which < SOME.length ? SOME[which] : members.get(which - SOME.length));
        }
        return all.toString();
    }

    /** The breaks of a text with `middle` in it, so that they are the same for another character of the same class. */
    private long breaks(BreakIterator iterator, String before, String middle, String after) {
        String text = before + middle + after;
        iterator.setText(text);
        long hash = 7;
        for (int at = iterator.next(); at != BreakIterator.DONE; at = iterator.next()) hash = hash * 1000003 + place(at, before, middle);
        // Java finds other sentences on the way back.
        for (int at = before.length() + middle.length(); kind == 3 && at <= text.length(); at++) {
            iterator.setText(text);
            hash = hash * 1000003 + place(iterator.preceding(at), before, middle);
        }
        return hash;
    }

    private static int place(int at, String before, String middle) {
        return at <= before.length() ? at : at >= before.length() + middle.length() ? at - middle.length() + 1 : 999;
    }

    /** Splits the classes by what the characters do between the texts of some pairs. Returns whether there are more. */
    private boolean split(List<String[]> around, IntStream characters) {
        long[] hashes = new long[CHARACTERS];
        int[] all = characters.toArray();
        IntStream.range(0, 64).parallel().forEach(part -> {
            BreakIterator iterator = iterator();
            for (int i = part; i < all.length; i += 64) {
                String middle = Character.toString(all[i]);
                long hash = 0;
                for (String[] each : around) {
                    // Would be one character with it.
                    if (all[i] >= 0xD800 && all[i] < 0xE000 && !each[0].isEmpty() && Character.isSurrogate(each[0].charAt(each[0].length() - 1))) continue;
                    hash = hash * 0x9E3779B97F4A7C15L + breaks(iterator, each[0], middle, each[1]);
                }
                hashes[all[i]] = hash;
            }
        });
        Map<List<Long>, Integer> numbers = new HashMap<>();
        List<Integer> first = new ArrayList<>();
        int[] split = new int[CHARACTERS];
        for (int c : all) {
            Integer number = numbers.putIfAbsent(List.of((long) classes[c], hashes[c]), numbers.size());
            if (number == null) {
                number = numbers.size() - 1;
                first.add(c);
            }
            split[c] = number;
        }
        boolean more = first.size() > members.size();
        members = first;
        classes = split;
        return more;
    }

    private void findClasses() {
        // Many pairs for some characters of each kind say which pairs matter. Those are for all characters, until there are no more classes.
        List<String[]> chosen = new ArrayList<>();
        Arrays.fill(classes, 0);
        // Some letters only join others of their script: one character of each kind for each script, and a letter from its middle, where the consonants are.
        Map<Character.UnicodeScript, Map<Integer, String>> scripts = new LinkedHashMap<>();
        for (int c = 0; c < CHARACTERS; c++) {
            if (!Character.isDefined(c)) continue;
            Map<Integer, String> script = scripts.computeIfAbsent(Character.UnicodeScript.of(c), key -> new LinkedHashMap<>());
            script.putIfAbsent(Character.getType(c), Character.toString(c));
            if (c % 64 == 40 && Character.getType(c) == Character.OTHER_LETTER) script.putIfAbsent(-1, Character.toString(c));
        }
        for (int before = -1; before != members.size(); ) {
            before = members.size();
            List<String[]> around = new ArrayList<>(chosen);
            for (Map<Integer, String> script : scripts.values()) {
                for (String each : script.values()) {
                    around.add(new String[] {each, ""});
                    around.add(new String[] {"", each});
                    String letter = script.get(-1);
                    if (letter == null) continue;
                    around.add(new String[] {each, letter});
                    around.add(new String[] {letter, each});
                    around.add(new String[] {letter + each, ""});
                    around.add(new String[] {"", each + letter});
                }
            }
            for (int i = 0; i < 1000; i++) around.add(new String[] {text(random.nextInt(5)), text(random.nextInt(4))});
            Map<List<Object>, Integer> kinds = new HashMap<>();
            split(around, IntStream.range(0, CHARACTERS).filter(c -> c < 0x3400 && Character.isDefined(c) || c < 0x10000 && c % 32 == 8 || c % 0x10000 >= 0xFFFE
                || Character.getType(c) == Character.NON_SPACING_MARK || Character.getType(c) == Character.COMBINING_SPACING_MARK
                || kinds.merge(List.of(classes[c], Character.getType(c), Character.UnicodeScript.of(c)), 1, Integer::sum) <= 3));
            List<Integer> found = members;
            BreakIterator iterator = iterator();
            int[] group = new int[found.size()];
            chosen.clear();
            for (int groups = 1; ; ) {
                int most = groups;
                int[] best = null;
                String[] pair = null;
                for (String[] each : around) {
                    Map<List<Long>, Integer> numbers = new HashMap<>();
                    int[] split = new int[group.length];
                    for (int i = 0; i < group.length; i++) {
                        List<Long> key = List.of((long) group[i], breaks(iterator, each[0], Character.toString(found.get(i)), each[1]));
                        numbers.putIfAbsent(key, numbers.size());
                        split[i] = numbers.get(key);
                    }
                    if (numbers.size() > most) {
                        most = numbers.size();
                        best = split;
                        pair = each;
                    }
                }
                if (best == null) break;
                group = best;
                groups = most;
                chosen.add(pair);
            }
            Arrays.fill(classes, 0);
            split(chosen, IntStream.range(0, CHARACTERS));
        }
    }

    private int first(BreakIterator iterator, int[] text, int length) {
        StringBuilder all = new StringBuilder();
        int[] at = new int[2 * length + 1];
        for (int i = 0; i < length; i++) {
            all.appendCodePoint(members.get(text[i]));
            at[all.length()] = i + 1;
        }
        iterator.setText(all.toString());
        int first = iterator.next();
        return first < 0 ? 0 : at[first];
    }

    private static final class State {
        final int[] text;
        /** The places in `text` where the part can still end, the last one first, and where it ends if nothing follows. */
        final int[] places;
        final int atEnd;
        final String key;
        final boolean isOpen;

        State(int[] text, int[] places, int atEnd, String key, boolean isOpen) {
            this.text = text;
            this.places = places;
            this.atEnd = atEnd;
            this.key = key;
            this.isOpen = isOpen;
        }

    }

    private State state(BreakIterator iterator, int[] text, List<int[]> after) {
        int[] all = Arrays.copyOf(text, text.length + 16);
        int[] ends = new int[after.size()];
        TreeSet<Integer> places = new TreeSet<>();
        boolean goesOn = false;
        for (int i = 0; i < ends.length; i++) {
            int[] more = after.get(i);
            System.arraycopy(more, 0, all, text.length, more.length);
            ends[i] = first(iterator, all, text.length + more.length);
            if (ends[i] > text.length) goesOn = true; else places.add(ends[i]);
        }
        List<Integer> last = new ArrayList<>(places.descendingSet());
        StringBuilder key = new StringBuilder().append(last.get(0) == text.length);
        for (int end : ends) key.append((char) (end > text.length ? 'A' + end - text.length : '0' + last.indexOf(end)));
        return new State(text, last.stream().mapToInt(i -> i).toArray(), ends[0], key.toString(), goesOn || last.size() > 1);
    }

    /** Where a place comes from when one more character was read: 0 for behind it, or the place of the state before with this number, from 1 on. */
    private static int source(State before, int at) {
        if (at > before.text.length) return 0;
        for (int i = 0; i < before.places.length; i++) if (before.places[i] == at) return i + 1;
        throw new IllegalStateException("a part that ends where it could not");
    }

    /** For each state and class: the next state and where its places come from, or that the part ends there. The last column is for the end of the text. */
    private void findStates(List<int[]> after) {
        BreakIterator iterator = iterator();
        int count = members.size();
        next.clear();
        List<State> states = new ArrayList<>();
        Map<String, Integer> numbers = new HashMap<>();
        states.add(state(iterator, new int[0], after));
        numbers.put(states.get(0).key, 0);
        for (int i = 0; i < states.size(); i++) {
            State from = states.get(i);
            List<int[]> row = new ArrayList<>();
            for (int c = 0; c < count; c++) {
                int[] text = Arrays.copyOf(from.text, from.text.length + 1);
                text[from.text.length] = c;
                State to = state(iterator, text, after);
                if (!to.isOpen) {
                    row.add(new int[] {ENDS, source(from, to.places[0])});
                    continue;
                }
                Integer number = numbers.putIfAbsent(to.key, states.size());
                if (number == null) {
                    number = states.size();
                    states.add(to);
                }
                int[] all = new int[1 + to.places.length];
                all[0] = number;
                for (int k = 0; k < to.places.length; k++) all[k + 1] = source(from, to.places[k]);
                row.add(all);
            }
            row.add(new int[] {ENDS, source(from, from.atEnd)});
            next.add(row);
        }
    }

    /** Where the machine ends the first part of a text of classes. */
    private int machine(int[] text) {
        int[] places = new int[1];
        int state = 0;
        for (int i = 0; ; i++) {
            int[] to = next.get(state).get(i < text.length ? text[i] : members.size());
            places[0] = i + 1;
            if (to[0] == ENDS) return places[to[1]];
            int[] moved = new int[to.length];
            for (int k = 1; k < to.length; k++) moved[k] = places[to[k]];
            places = moved;
            state = to[0];
        }
    }

    /** Learns the machine from what follows a beginning of a text. Where it is wrong, it learns from the text that shows it. */
    private void learn() {
        int count = members.size();
        List<int[]> after = new ArrayList<>();
        after.add(new int[0]);
        for (int i = 0; i < count; i++) after.add(new int[] {i});
        BreakIterator iterator = iterator();
        while (true) {
            findStates(after);
            int wrong = 0;
            for (int i = 0; i < 2000000 && wrong < 20; i++) {
                // Few classes at once find more.
                int[] few = random.ints(1 + random.nextInt(6), 0, count).toArray();
                int[] text = random.ints(1 + random.nextInt(14), 0, few.length).map(k -> few[k]).toArray();
                if (machine(text) == first(iterator, text, text.length)) continue;
                wrong++;
                for (int from = 1; from < text.length; from++) {
                    int[] end = Arrays.copyOfRange(text, from, text.length);
                    if (after.stream().noneMatch(each -> Arrays.equals(each, end))) after.add(end);
                }
            }
            if (wrong == 0) return;
        }
    }

    private static void print(String name, String comment, List<String> all) {
        System.out.println();
        System.out.println("    /** " + comment + " */");
        System.out.println("    static final String[] " + name + " = {");
        for (String each : all) {
            StringBuilder line = new StringBuilder("        \"");
            for (int i = 0; i < each.length(); i++) {
                char c = each.charAt(i);
                line.append(c < 0x100 ? String.format("\\%03o", (int) c) : String.format("\\u%04x", (int) c));
                if (line.length() > 150 && i < each.length() - 1) {
                    System.out.println(line.append("\" +"));
                    line = new StringBuilder("            \"");
                }
            }
            System.out.println(line.append("\","));
        }
        System.out.println("    };");
    }

    public static void main(String[] args) {
        List<String> characters = new ArrayList<>();
        List<String> machines = new ArrayList<>();
        List<String> hashes = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            BreakTable table = new BreakTable(i);
            table.findClasses();
            table.learn();
            StringBuilder runs = new StringBuilder().append((char) table.members.size());
            for (int c = 0; c < CHARACTERS; c++) {
                if (c == 0 || table.classes[c] != table.classes[c - 1]) runs.append((char) (table.classes[c] << 8 | c >> 16)).append((char) c);
            }
            characters.add(runs.toString());
            StringBuilder machine = new StringBuilder();
            if (table.next.size() > 64) throw new IllegalStateException("more states than a long has bits");
            for (List<int[]> row : table.next) {
                for (int[] each : row) {
                    if (each.length > 3) throw new IllegalStateException("more than two places");
                    machine.append((char) (each[0] | each[1] << 8 | (each.length > 2 ? each[2] << 12 : 0)));
                }
            }
            machines.add(machine.toString());
            hashes.add("" + table.iterator().hashCode());
        }
        System.out.println("package sun.text;");
        System.out.println();
        System.out.println("/** Where the parts of a text end. Made by scripts/BreakTable.java from the answers of Java 17. Do not edit. */");
        System.out.println("final class BreakTable {");
        System.out.println("    /** The hash code of the iterator for characters, words, lines and sentences. */");
        System.out.println("    static final int[] HASHES = {" + String.join(", ", hashes) + "};");
        print("CHARACTERS", "How many classes of characters there are, and then for each run of a class: the class and the upper bits of its first character, and the lower ones.", characters);
        print("MACHINES", "For each state and class, and the end of the text, what comes next, as RuleBasedBreakIterator reads it.", machines);
        System.out.println();
        System.out.println("    private BreakTable() {}");
        System.out.println("}");
    }
}
