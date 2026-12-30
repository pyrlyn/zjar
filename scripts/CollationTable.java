import java.text.CollationElementIterator;
import java.text.Collator;
import java.text.Normalizer;
import java.text.Normalizer.Form;
import java.text.RuleBasedCollator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Prints library/java/text/CollationTable.java: in which order the collators of Java 17 put characters. The order is found
 * by what they answer for each character and for strings of two and three, not by their rules, and is written down as
 * rules of our own. The fixture library/collator-locales compares what both make of them.
 *
 * <p>java scripts/CollationTable.java
 */
public final class CollationTable {
    private static final int UNKNOWN = 0x7FFF0000;

    public static void main(String[] args) throws Exception {
        // Collators with the same rules are equal.
        Map<Collator, List<String>> all = new LinkedHashMap<>();
        all.put(Collator.getInstance(Locale.ROOT), new ArrayList<>());
        Locale[] locales = Collator.getAvailableLocales();
        Arrays.sort(locales, (a, b) -> a.toString().compareTo(b.toString()));
        for (Locale locale : locales) all.computeIfAbsent(Collator.getInstance(locale), key -> new ArrayList<>()).add(locale.toString());
        System.out.println("package java.text;");
        System.out.println();
        System.out.println("/** In which order collators put characters. Made by scripts/CollationTable.java from the answers of Java 17. Do not edit. */");
        System.out.println("final class CollationTable {");
        System.out.println("    /** The locales of each order. The first order is that of all others. */");
        System.out.println("    static final String[] LOCALES = {");
        for (List<String> names : all.values()) System.out.println("        \"" + String.join(" ", names) + "\",");
        System.out.println("    };");
        System.out.println();
        System.out.println("    /** The hash code of each collator. */");
        System.out.println("    static final int[] HASHES = {" + String.join(", ", all.keySet().stream().map(each -> "" + each.hashCode()).toList()) + "};");
        System.out.println();
        System.out.println("    private CollationTable() {}");
        System.out.println();
        System.out.println("    /** The order as rules. */");
        System.out.println("    static String rules(int number) {");
        System.out.println("        return switch (number) {");
        int number = 0;
        for (Collator each : all.keySet()) {
            String rules = new Order((RuleBasedCollator) each).rules();
            System.out.println("            case " + number++ + " ->");
            print(rules);
        }
        System.out.println("            default -> throw new AssertionError();");
        System.out.println("        };");
        System.out.println("    }");
        System.out.println("}");
    }

    private static void print(String text) {
        StringBuilder line = new StringBuilder();
        for (int at = 0; at < text.length(); at++) {
            char c = text.charAt(at);
            if (c == '"' || c == '\\') line.append('\\').append(c);
            else if (c >= ' ' && c < 0x7F) line.append(c);
            else if (c < ' ') line.append(String.format("\\%03o", (int) c));
            else line.append(String.format("\\u%04x", (int) c));
            if (line.length() > 110 || at == text.length() - 1) {
                System.out.println("                \"" + line + "\"" + (at == text.length() - 1 ? ";" : " +"));
                line.setLength(0);
            }
        }
    }

    private static final class Order {
        private final RuleBasedCollator collator;
        /** The first element of a string, and the strings that have it. */
        private final TreeMap<Integer, TreeSet<String>> strings = new TreeMap<>();
        private final Map<String, int[]> elements = new LinkedHashMap<>();
        private final Map<Integer, String> byValue = new TreeMap<>();

        Order(RuleBasedCollator collator) {
            this.collator = (RuleBasedCollator) collator.clone();
            this.collator.setDecomposition(Collator.NO_DECOMPOSITION);
            this.collator.setStrength(Collator.TERTIARY);
        }

        static int[] elements(RuleBasedCollator collator, String text) {
            CollationElementIterator iterator = collator.getCollationElementIterator(text);
            int[] all = new int[3 * text.length() + 8];
            int count = 0;
            for (int value; (value = iterator.next()) != CollationElementIterator.NULLORDER; ) all[count++] = value;
            return Arrays.copyOf(all, count);
        }

        private int[] elements(String text) {
            return elements(collator, text);
        }

        private int[] both(String a, String b) {
            int[] first = elements.get(a);
            int[] second = elements.get(b);
            if (first == null) first = elements(a);
            if (second == null) second = elements(b);
            int[] all = Arrays.copyOf(first, first.length + second.length);
            System.arraycopy(second, 0, all, first.length, second.length);
            return all;
        }

        private void add(String text, int[] its) {
            elements.put(text, its);
            strings.computeIfAbsent(its[0], key -> new TreeSet<>()).add(text);
            if (its.length == 1) byValue.putIfAbsent(its[0], text);
        }

        String rules() throws Exception {
            List<String> known = new ArrayList<>();
            // Java looks for the others in the same table, with only the low 18 bits.
            for (int c = 0; c < 0x40000; c++) {
                if (c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE) continue;
                String text = Character.toString(c);
                int[] its = elements(text);
                if (its.length > 0 && its[0] == UNKNOWN) continue;
                // Java takes the characters with accents apart, but not Hangul.
                boolean isHangul = c >= 0xAC00 && c <= 0xD7A3;
                if (!isHangul && !Normalizer.normalize(text, Form.NFD).equals(text)) continue;
                if (!isHangul && !Character.isIdeographic(c)) known.add(text);
                // Nothing if it is only a part of strings.
                if (its.length > 0) add(text, its);
            }
            // Strings of two, which are never of Hangul or Han, and then what a third character makes of the characters in them.
            TreeSet<String> parts = new TreeSet<>();
            List<String> pairs = new ArrayList<>();
            for (String a : known) {
                for (String b : known) {
                    int[] its = elements(a + b);
                    if (its.length == 0 || Arrays.equals(its, both(a, b))) continue;
                    // A Thai or Lao vowel that changes places is no string.
                    if (elements.containsKey(a) && elements.containsKey(b) && Arrays.equals(its, both(b, a))) continue;
                    pairs.add(a + b);
                    parts.add(a);
                    parts.add(b);
                }
            }
            for (String pair : pairs) add(pair, elements(pair));
            // An accent can stand in the middle, also if it makes no string with the letter before it.
            TreeSet<String> middle = new TreeSet<>(parts);
            for (String each : known) {
                int type = Character.getType(each.codePointAt(0));
                if (type == Character.NON_SPACING_MARK || type == Character.MODIFIER_SYMBOL) middle.add(each);
            }
            for (String a : parts) {
                for (String b : middle) {
                    for (String c : parts) {
                        int[] its = elements(a + b + c);
                        if (its.length == 0 || Arrays.equals(its, both(a + b, c)) || Arrays.equals(its, both(a, b + c))) continue;
                        add(a + b + c, its);
                    }
                }
            }
            StringBuilder rules = new StringBuilder();
            int now = 0;
            for (var entry : strings.entrySet()) {
                int value = entry.getKey();
                for (String text : entry.getValue()) {
                    if (value >>> 16 != now >>> 16) {
                        rules.append('<');
                        now = (now & 0xFFFF0000) + 0x10000;
                    } else if (value >>> 8 != now >>> 8) {
                        rules.append(';');
                        now = (now & 0xFFFFFF00) + 0x100;
                    } else if (value != now) {
                        rules.append(',');
                        now++;
                    } else {
                        rules.append('=');
                    }
                    if (value != now) throw new AssertionError(String.format("a gap between %x and %x", now, value));
                    quote(rules, text);
                    int[] its = elements.get(text);
                    if (its.length > 1) rules.append('/');
                    for (int i = 1; i < its.length; i++) quote(rules, byValue.get(its[i]));
                }
            }
            if (isFrench()) rules.append('@');
            if (turnsVowels()) rules.append(isFrench() ? "=''" : "").append('!');
            return rules.toString();
        }

        private boolean isFrench() {
            return collator.compare("q\u0301q", "qq\u0301") < 0;
        }

        private boolean turnsVowels() {
            return Arrays.equals(elements("\u0e40\u0e01"), both("\u0e01", "\u0e40"));
        }

        private static void quote(StringBuilder to, String text) {
            for (int at = 0; at < text.length(); at++) {
                char c = text.charAt(at);
                boolean isPlain = c >= '0' && c <= '9' || (c | 0x20) >= 'a' && (c | 0x20) <= 'z' || c >= 0x7F;
                if (isPlain) to.append(c); else to.append('\'').append(c).append('\'');
            }
        }
    }
}
