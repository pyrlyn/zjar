import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Prints library/sun/text/NameTable.java: the names of the characters that have another one than their block and number.
 *
 * <p>java scripts/CharacterNames.java
 */
public final class CharacterNames {
    /** All ASCII characters from # on but the backslash. */
    private static final int DIGITS = 91, SHORT = 46;

    public static void main(String[] args) {
        List<String[]> names = new ArrayList<>();
        StringBuilder runs = new StringBuilder();
        Map<String, Integer> counts = new HashMap<>();
        int end = 0, start = -1;
        for (int c = 0; c <= Character.MAX_CODE_POINT + 1; c++) {
            String name = c > Character.MAX_CODE_POINT ? null : Character.getName(c);
            String number = Integer.toHexString(c).toUpperCase(Locale.ROOT);
            if (name != null && name.equals(Character.UnicodeBlock.of(c).toString().replace('_', ' ') + " " + number)) name = null;
            if (name == null) {
                if (start >= 0) {
                    runs.append(' ').append(Integer.toString(start - end, 36)).append(' ').append(Integer.toString(c - start, 36));
                    end = c;
                    start = -1;
                }
                continue;
            }
            if (start < 0) start = c;
            if (name.indexOf('#') >= 0) throw new IllegalStateException(name);
            String[] words = (name + "|").replace("-" + number + "|", "-#").replace("|", "").replace("-", " -").split(" ", -1);
            names.add(words);
        }
        StringBuilder text = new StringBuilder();
        List<String[]> parts = new ArrayList<>();
        List<Integer> shared = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            String[] words = names.get(i), before = i % 64 == 0 ? new String[0] : names.get(i - 1);
            int same = 0;
            while (same < words.length && same < before.length && words[same].equals(before[same])) same++;
            shared.add(same);
            parts.add(words);
            for (int k = same; k < words.length; k++) counts.merge(words[k], 1, Integer::sum);
        }
        List<String> all = new ArrayList<>(counts.keySet());
        all.sort(Comparator.comparing((String word) -> -counts.get(word)).thenComparing(Comparator.naturalOrder()));
        Map<String, Integer> numbers = new HashMap<>();
        for (String word : all) numbers.put(word, numbers.size());
        for (int i = 0; i < parts.size(); i++) {
            String[] words = parts.get(i);
            digit(text, shared.get(i));
            digit(text, words.length - shared.get(i));
            for (int k = shared.get(i); k < words.length; k++) {
                int number = numbers.get(words[k]);
                if (number < SHORT * DIGITS) {
                    digit(text, number / DIGITS);
                } else {
                    number -= SHORT * DIGITS;
                    digit(text, SHORT + number / (DIGITS * DIGITS));
                    digit(text, number / DIGITS % DIGITS);
                }
                digit(text, number % DIGITS);
            }
        }
        System.out.println("package sun.text;");
        System.out.println();
        System.out.println("/** The names of the characters. Made by scripts/CharacterNames.java from the answers of Java 17. Do not edit. */");
        System.out.println("final class NameTable {");
        print("Before each run the number of characters without a name here, then its length, to the base 36.", "RUNS", runs.substring(1));
        print("The words, the most frequent ones first. # is for the number of the character.", "WORDS", String.join(" ", all));
        print("For each name how many words it has from the one before, how many others, and their numbers.", "NAMES", text.toString());
        System.out.println();
        System.out.println("    private NameTable() {}");
        System.out.println("}");
    }

    private static void digit(StringBuilder to, int value) {
        if (value >= DIGITS) throw new IllegalStateException();
        to.append((char) ('#' + value + ('#' + value >= '\\' ? 1 : 0)));
    }

    /** A constant of a class file has at most 65535 bytes. */
    private static void print(String comment, String name, String text) {
        System.out.println("    /** " + comment + " */");
        System.out.print("    static final String[] " + name + " = {");
        for (int i = 0; i < text.length(); i += 60000) {
            String part = text.substring(i, Math.min(i + 60000, text.length()));
            System.out.print("\n        \"\"");
            for (int k = 0; k < part.length(); k += 140) System.out.print("\n            + \"" + part.substring(k, Math.min(k + 140, part.length())) + "\"");
            System.out.print(",");
        }
        System.out.println("\n    };");
    }
}
