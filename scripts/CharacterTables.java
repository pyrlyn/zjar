import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Prints src/character_tables.h: what Java 17 says about each character, as
 * its own Character and String classes answer.
 */
public final class CharacterTables {
    private static final int END = Character.MAX_CODE_POINT + 1;

    public static void main(String[] args) {
        System.out.println("// Made by scripts/CharacterTables.java from the answers of Java 17, which has the");
        System.out.println("// characters of Unicode 13. Do not edit.");
        kinds();
        values();
        capitals();
    }

    /** The kinds of characters, and where each run of one kind starts. */
    private static void kinds() {
        Map<String, Integer> kinds = new LinkedHashMap<>();
        List<String> runs = new ArrayList<>();
        int last = -1;
        for (int c = 0; c < END; c++) {
            int flags = (Character.isMirrored(c) ? 1 : 0) | (Character.isAlphabetic(c) ? 2 : 0) | (Character.isIdeographic(c) ? 4 : 0)
                | (Character.isUpperCase(c) ? 8 : 0) | (Character.isLowerCase(c) ? 16 : 0);
            String kind = "{" + Character.getType(c) + ", " + Character.getDirectionality(c) + ", " + flags + ", "
                + (Character.toUpperCase(c) - c) + ", " + (Character.toLowerCase(c) - c) + ", " + (Character.toTitleCase(c) - c) + "}";
            int number = kinds.computeIfAbsent(kind, k -> kinds.size());
            if (number != last) runs.add("{" + c + ", " + number + "}");
            last = number;
        }
        System.out.println();
        System.out.println("// The type, the direction, the flags, and what to add for upper, lower and title case.");
        print("struct kind", "kinds", new ArrayList<>(kinds.keySet()));
        System.out.println();
        System.out.println("// The first character of a run and its kind.");
        print("struct run", "runs", runs);
    }

    /** Runs of numeric values: the first is that, and each other is one more if it is not negative. */
    private static void values() {
        List<String> runs = new ArrayList<>();
        int next = -3;
        for (int c = 0; c < END; c++) {
            int value = Character.getNumericValue(c);
            if (value != next) runs.add("{" + c + ", " + value + "}");
            next = value < 0 ? value : value + 1;
        }
        System.out.println();
        System.out.println("// The first character of a run and its numeric value.");
        print("struct run", "values", runs);
    }

    /** The characters that become more than one in upper case, or another than Character says. */
    private static void capitals() {
        List<String> all = new ArrayList<>();
        for (int c = 0; c < END; c++) {
            if (c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE) continue;
            String upper = Character.toString(c).toUpperCase(Locale.ROOT);
            if (upper.equals(Character.toString(Character.toUpperCase(c)))) continue;
            StringBuilder units = new StringBuilder();
            for (int i = 0; i < 3; i++) units.append(i == 0 ? "" : ", ").append(i < upper.length() ? (int) upper.charAt(i) : 0);
            if (c > Character.MAX_VALUE || upper.length() > 3) throw new IllegalStateException("does not fit: " + c);
            all.add("{" + c + ", {" + units + "}}");
        }
        System.out.println();
        System.out.println("// The characters that become up to three others in upper case.");
        print("struct capital", "capitals", all);
    }

    private static void print(String type, String name, List<String> elements) {
        System.out.println("static const " + type + " " + name + "[] = {");
        StringBuilder line = new StringBuilder("   ");
        for (String element : elements) {
            if (line.length() + element.length() > 160) {
                System.out.println(line);
                line = new StringBuilder("   ");
            }
            line.append(' ').append(element).append(',');
        }
        System.out.println(line);
        System.out.println("};");
    }
}
