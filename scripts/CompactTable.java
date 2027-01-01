import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamClass;
import java.io.Serializable;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

/**
 * Prints library/sun/util/resources/CompactTable.java: how each locale of the Java that runs this writes short numbers.
 *
 * <p>java scripts/CompactTable.java
 */
public class CompactTable {
    private static final StringBuilder RESULT = new StringBuilder();

    private static void table(String name, String comment, List<String> lines) {
        RESULT.append("\n    /** ").append(comment).append(" */\n    static final String ").append(name).append(" = \"\\n\"");
        StringBuilder line = new StringBuilder();
        for (String part : lines) {
            if (part.contains("\n")) throw new IllegalStateException(part);
            line.append(part.replace("\\", "\\\\").replace("\"", "\\\"")).append("\\n");
            if (line.length() < 150) continue;
            RESULT.append("\n        + \"").append(line).append('"');
            line.setLength(0);
        }
        if (line.length() > 0) RESULT.append("\n        + \"").append(line).append('"');
        RESULT.append(";\n");
    }

    private static int index(List<String> all, String one) {
        if (!all.contains(one)) all.add(one);
        return all.indexOf(one);
    }

    /** What its serialized form tells, which the documentation of Java describes. */
    private static CompactNumberFormat read(NumberFormat format) throws IOException, ClassNotFoundException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(format);
        }
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray())) {
            @Override
            protected Class<?> resolveClass(ObjectStreamClass type) throws IOException, ClassNotFoundException {
                return type.getName().equals("java.text.CompactNumberFormat") ? CompactNumberFormat.class : super.resolveClass(type);
            }
        }) {
            return (CompactNumberFormat) in.readObject();
        }
    }

    /** The names of the locales whose rows count for a locale, the nearest first, as `Numbers.row` looks for them. */
    private static List<String> wider(Locale locale) {
        List<String> all = new ArrayList<>();
        for (String script : locale.getScript().isEmpty() ? new String[] {""} : new String[] {"_#" + locale.getScript(), ""}) {
            for (int i = 0; i < 3; i++) {
                String country = i < 2 ? locale.getCountry() : "", variant = i == 0 ? locale.getVariant() : "";
                String name = locale.getLanguage() + ((script + country + variant).isEmpty() ? "" : "_" + country) + (variant.isEmpty() ? "" : "_" + variant);
                all.add(name + script);
            }
        }
        all.add("");
        return all;
    }

    public static void main(String[] args) throws Exception {
        List<String> patterns = new ArrayList<>(List.of("")), rows = new ArrayList<>(), rules = new ArrayList<>();
        TreeMap<String, String> locales = new TreeMap<>();
        for (Locale locale : Locale.getAvailableLocales()) {
            if (locale.hasExtensions()) continue;
            String line = "";
            Object rule = null;
            for (NumberFormat.Style style : NumberFormat.Style.values()) {
                CompactNumberFormat format = read(NumberFormat.getCompactNumberInstance(locale, style));
                StringBuilder row = new StringBuilder();
                int power = 0;
                for (String pattern : format.compactPatterns) {
                    if (pattern.indexOf('@') >= 0) throw new IllegalStateException(pattern);
                    // Most patterns have as many zeros as the numbers have digits before their thousands.
                    row.append((char) ('0' + index(patterns, pattern.replaceAll("(?<!0)0{" + (power++ % 3 + 1) + "}(?!0)", "@"))));
                }
                line += "|" + index(rows, row.toString());
                rule = format.pluralRules;
            }
            locales.put(locale.toString(), line + "|" + index(rules, (String) rule));
        }
        List<String> lines = new ArrayList<>();
        // The wider ones have shorter names, so that it is known which of them have a line.
        Locale[] all = Locale.getAvailableLocales();
        Arrays.sort(all, Comparator.comparingInt((Locale locale) -> locale.toString().length()));
        TreeMap<String, String> kept = new TreeMap<>();
        for (Locale locale : all) {
            if (locale.hasExtensions()) continue;
            String line = locales.get(locale.toString()), other = null;
            for (String wider : wider(locale)) if (other == null) other = kept.get(wider);
            if (line.equals(other)) continue;
            kept.put(locale.toString(), line);
            lines.add(locale + line);
        }
        lines.sort(null);
        table("LOCALES", "Each locale with the numbers of its rows for the short and the long style, and of its rules. One that has what a wider one has is not here.", lines);
        table("ROWS", "For each power of ten one character, which is 48 more than the number of the pattern.", rows);
        table("PATTERNS", "The patterns, with an @ for the 1 to 3 zeros that most patterns for this power of ten have.", patterns);
        table("RULES", "Which numbers have which plural.", rules);
        String text = "package sun.util.resources;\n\nimport java.util.Locale;\n\n/** Short numbers in all locales. Made by scripts/CompactTable.java. */\npublic final class CompactTable {\n    private CompactTable() {}\n\n"
            + "    /** Those of a style, then the rules. */\n    public static String[] patterns(Locale locale, boolean full) {\n        String[] parts = Texts.cut(Numbers.row(LOCALES, locale), '|');\n"
            + "        String row = Texts.cut(ROWS, '\\n')[Integer.parseInt(parts[full ? 2 : 1]) + 1];\n        String[] all = Texts.cut(PATTERNS, '\\n');\n        String[] result = new String[row.length() + 1];\n"
            + "        for (int i = 0; i < row.length(); i++) result[i] = all[row.charAt(i) - '0' + 1].replace(\"@\", \"000\".substring(2 - i % 3));\n        result[row.length()] = Texts.cut(RULES, '\\n')[Integer.parseInt(parts[3]) + 1];\n        return result;\n    }\n";
        for (char c : (text + RESULT.append("}\n")).toCharArray()) System.out.print(c < 128 ? String.valueOf(c) : String.format("\\u%04x", (int) c));
    }
}

/** A class for the fields of the one in java.text. Only the last part of its name has to be the same. */
final class CompactNumberFormat implements Serializable {
    private static final long serialVersionUID = 7128367218649234678L;

    String[] compactPatterns;
    String pluralRules;
}
