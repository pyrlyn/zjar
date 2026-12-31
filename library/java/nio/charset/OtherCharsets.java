package java.nio.charset;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

/** Finds the charsets that are not in `StandardCharsets`, and what CharsetList says of all. */
final class OtherCharsets {
    /** By the name or an alias in lower case. */
    private static final Map<String, String[]> LINES = new HashMap<>();
    /** By the name. */
    private static final Map<String, String[]> NAMES = new HashMap<>();

    static {
        for (String text : CharsetList.LINES) {
            String[] line = words(text);
            NAMES.put(line[0], line);
            LINES.put(lower(line[0]), line);
            for (int i = 3; i < line.length; i++) LINES.put(lower(line[i]), line);
        }
    }

    private OtherCharsets() {
    }

    /** Not `String.split`, which would bring regular expressions to each program that names a charset. */
    private static String[] words(String line) {
        int count = 1;
        for (int i = 0; i < line.length(); i++) if (line.charAt(i) == ' ') count++;
        String[] words = new String[count];
        for (int i = 0, from = 0; i < count; i++) {
            int to = i + 1 == count ? line.length() : line.indexOf(' ', from);
            words[i] = line.substring(from, to);
            from = to + 1;
        }
        return words;
    }

    private static String lower(String name) {
        char[] small = name.toCharArray();
        for (int i = 0; i < small.length; i++) if (small[i] >= 'A' && small[i] <= 'Z') small[i] += 'a' - 'A';
        return new String(small);
    }

    /** The charset with this legal name, or null if Java has none either. */
    static Charset find(String name) {
        String[] line = LINES.get(lower(name));
        return line == null ? null : OtherCharset.of(line[0], Arrays.copyOfRange(line, 3, line.length));
    }

    static SortedMap<String, Charset> all() {
        TreeMap<String, Charset> all = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String name : NAMES.keySet()) all.put(name, Charset.forName(name));
        return Collections.unmodifiableSortedMap(all);
    }

    static String oldName(Charset charset) {
        return charset instanceof OtherCharset ? NAMES.get(charset.name())[1] : charset.name();
    }

    /** Whether the charset with this name has all characters of the other one. */
    static boolean contains(String name, Charset cs) {
        String other = cs.name();
        return other.equals(name) || CharsetList.SETS[Integer.parseInt(NAMES.get(name)[2])].contains(" " + other + " ");
    }

    /** What a constructor of a charset does with its names: looks at them and gives the set of the aliases. */
    static Set<String> named(String name, String[] aliases) {
        CharsetNames.check(name);
        if (aliases == null) return Collections.unmodifiableSet(new HashSet<>());
        for (String alias : aliases) CharsetNames.check(alias);
        Set<String> set = new HashSet<>(aliases.length);
        Collections.addAll(set, aliases);
        return Collections.unmodifiableSet(set);
    }
}
