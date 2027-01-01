import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale.LanguageRange;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Prints library/java/util/LanguageEquivalents.java: what LanguageRange.parse of the Java that runs
 * this adds for a language, and for a region or variant. They come from the registry of IANA.
 */
public final class LanguageEquivalents {
    /** The tags of the registry that are not made by the rules, and which no single language leads to. */
    private static final List<String> OLD = List.of("art-lojban", "cel-gaulish", "en-gb-oed", "en-gb-oxendict", "i-ami", "i-bnn", "i-default", "i-enochian",
            "i-hak", "i-klingon", "i-lux", "i-mingo", "i-navajo", "i-pwn", "i-tao", "i-tay", "i-tsu", "no-bok", "no-nyn", "sgn-be-fr", "sgn-be-nl", "sgn-ch-de",
            "zh-guoyu", "zh-hakka", "zh-min", "zh-min-nan", "zh-xiang");

    /** The codes of scripts, and the two of Chinese that Unicode has as one. */
    private static final List<String> SCRIPTS = scripts();

    private static List<String> scripts() {
        List<String> all = new ArrayList<>(List.of("hans", "hant"));
        for (int i = 0; i < 26 * 26 * 26 * 26; i++) {
            String code = "" + (char) ('a' + i / 17576) + (char) ('a' + i / 676 % 26) + (char) ('a' + i / 26 % 26) + (char) ('a' + i % 26);
            try {
                Character.UnicodeScript.forName(code);
                all.add(code);
            } catch (IllegalArgumentException none) {
                // Not one.
            }
        }
        return all;
    }

    public static void main(String[] args) {
        List<String> parts = new ArrayList<>(List.of("heploc", "alalc97"));
        for (int i = 0; i < 26 * 26; i++) parts.add("" + (char) ('a' + i / 26) + (char) ('a' + i % 26));
        for (int i = 0; i < 1000; i++) parts.add(String.format("%03d", i));
        Map<String, String> regions = new TreeMap<>();
        for (String part : parts) for (String other : others("qqq-" + part)) regions.put(part, other.substring(4));
        // Of several in one range the first one in this order counts.
        List<String> order = new ArrayList<>(regions.keySet());
        order.sort((a, b) -> a.equals(b) ? 0 : others("qqq-" + a + "-" + b).equals(List.of("qqq-" + regions.get(a) + "-" + b)) ? -1 : 1);

        ArrayDeque<String> todo = new ArrayDeque<>(OLD);
        for (int i = 0; i < 27 * 26 * 26; i++) todo.add((i / 676 == 0 ? "" : "" + (char) ('a' + i / 676 - 1)) + (char) ('a' + i / 26 % 26) + (char) ('a' + i % 26));
        for (String three : List.of("sgn", "zh")) for (int i = 26 * 26; i < 27 * 26 * 26; i++) todo.add(three + "-" + (char) ('a' + i / 676 - 1) + (char) ('a' + i / 26 % 26) + (char) ('a' + i % 26));
        Map<String, List<String>> languages = new TreeMap<>();
        while (!todo.isEmpty()) {
            String language = todo.remove();
            if (languages.containsKey(language)) continue;
            List<String> others = others(language);
            int dash = language.lastIndexOf('-');
            String region = dash < 0 ? null : regions.get(language.substring(dash + 1));
            if (region != null) others.remove(language.substring(0, dash + 1) + region);
            languages.put(language, others);
            todo.addAll(others);
            if (others.isEmpty()) continue;
            // What one with a script leads to differs from what the rules make of the one without.
            for (String script : SCRIPTS) {
                String tag = language + "-" + script;
                List<String> made = others.stream().map(one -> one + "-" + script).collect(Collectors.toList());
                List<String> found = others(tag);
                if (region != null) found.remove(language.substring(0, dash + 1) + region + "-" + script);
                if (!found.equals(made)) languages.put(tag, found);
            }
        }
        languages.values().removeIf(List::isEmpty);

        System.out.println("package java.util;\n");
        System.out.println("/** What LanguageRange.parse adds. Written by scripts/LanguageEquivalents.java. */");
        System.out.println("final class LanguageEquivalents {");
        System.out.println("    private LanguageEquivalents() {}\n");
        System.out.println("    /** Regions and variants, each with what it is replaced with. */");
        System.out.println("    static final String[] PARTS = {");
        print(order.stream().map(one -> one + " " + regions.get(one)).collect(Collectors.toList()));
        System.out.println("    };\n");
        System.out.println("    /** Each language with the others that it is replaced with. */");
        System.out.println("    static final String LANGUAGES =");
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (Map.Entry<String, List<String>> one : languages.entrySet()) {
            String text = one.getKey() + " " + String.join(" ", one.getValue()) + ";";
            if (line.length() + text.length() > 130) {
                lines.add(line.toString());
                line.setLength(0);
            }
            line.append(text);
        }
        lines.add(line.toString());
        System.out.println("            \"" + String.join("\"\n            + \"", lines) + "\";");
        System.out.println("}");
    }

    private static void print(List<String> all) {
        for (int i = 0; i < all.size(); i += 8) {
            System.out.println("        " + all.subList(i, Math.min(all.size(), i + 8)).stream().map(one -> '"' + one + '"').collect(Collectors.joining(", ")) + ",");
        }
    }

    private static List<String> others(String range) {
        List<String> all = LanguageRange.parse(range).stream().map(LanguageRange::getRange).collect(Collectors.toList());
        return new ArrayList<>(all.subList(1, all.size()));
    }
}
