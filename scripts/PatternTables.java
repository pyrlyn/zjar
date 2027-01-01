import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

/**
 * Prints library/java/util/regex/Scripts.java: the scripts and blocks of Unicode as Java 17 knows them, with their names.
 *
 * <p>java scripts/PatternTables.java
 */
public final class PatternTables {
    private static final int END = Character.MAX_CODE_POINT + 1;

    public static void main(String[] args) {
        System.out.println("package java.util.regex;");
        System.out.println();
        System.out.println("import java.util.Arrays;");
        System.out.println();
        System.out.println("/**");
        System.out.println(" * The scripts and blocks of the characters. Made by scripts/PatternTables.java from the answers of Java 17, which has");
        System.out.println(" * the characters of Unicode 13. Do not edit.");
        System.out.println(" */");
        System.out.println("final class Scripts {");
        List<String> names = new ArrayList<>();
        Map<Character.UnicodeScript, String> codes = codes();
        for (Character.UnicodeScript script : Character.UnicodeScript.values()) {
            names.add(script.name() + codes.getOrDefault(script, ""));
        }
        print("The names of the scripts, each with its code.", "SCRIPT_NAMES", names);
        runs("SCRIPTS", c -> Character.UnicodeScript.of(c).ordinal());

        List<Character.UnicodeBlock> blocks = new ArrayList<>();
        blocks.add(null);
        names.clear();
        names.add("");
        for (int c = 0; c < END; c++) {
            Character.UnicodeBlock block = Character.UnicodeBlock.of(c);
            if (blocks.contains(block)) continue;
            blocks.add(block);
            names.add(blockNames(block));
        }
        print("The names of the blocks. Each can also have no spaces, and the first _ for all but letters and digits.", "BLOCK_NAMES", names);
        runs("BLOCKS", c -> blocks.indexOf(Character.UnicodeBlock.of(c)));

        System.out.println();
        System.out.println("    private Scripts() {");
        System.out.println("    }");
        System.out.println();
        System.out.println("    /** The characters of a script, or null when there is none with this name. */");
        System.out.println("    static int[] script(String name) {");
        System.out.println("        return find(SCRIPT_NAMES, SCRIPTS, name.toUpperCase());");
        System.out.println("    }");
        System.out.println();
        System.out.println("    /** The characters of a block, or null when there is none with this name. */");
        System.out.println("    static int[] block(String name) {");
        System.out.println("        return find(BLOCK_NAMES, BLOCKS, name.toUpperCase());");
        System.out.println("    }");
        System.out.println();
        System.out.println("    private static int[] find(String names, String runs, String name) {");
        System.out.println("        if (name.isEmpty()) return null;");
        System.out.println("        int number = 0;");
        System.out.println("        for (String all : names.split(\";\")) {");
        System.out.println("            String[] each = all.split(\"=\");");
        System.out.println("            boolean found = name.equals(each[0].replace(' ', '_').replace('-', '_'));");
        System.out.println("            for (String one : each) found |= name.equals(one) || name.equals(one.replace(\" \", \"\"));");
        System.out.println("            if (found) return characters(runs, number);");
        System.out.println("            number++;");
        System.out.println("        }");
        System.out.println("        return null;");
        System.out.println("    }");
        System.out.println();
        System.out.println("    private static int[] characters(String runs, int number) {");
        System.out.println("        int[] all = new int[runs.length()];");
        System.out.println("        int size = 0, c = 0;");
        System.out.println("        for (int i = 0; i < runs.length(); i += 2) {");
        System.out.println("            int next = c + ((runs.charAt(i) & 31) << 16) + runs.charAt(i + 1);");
        System.out.println("            if (runs.charAt(i) >> 5 == number) {");
        System.out.println("                all[size++] = c;");
        System.out.println("                all[size++] = next;");
        System.out.println("            }");
        System.out.println("            c = next;");
        System.out.println("        }");
        System.out.println("        return Arrays.copyOf(all, size);");
        System.out.println("    }");
        System.out.println("}");
    }

    /** Each code of four letters that Java knows, with a = before it. */
    private static Map<Character.UnicodeScript, String> codes() {
        Map<Character.UnicodeScript, String> all = new TreeMap<>();
        for (int i = 0; i < 26 * 26 * 26 * 26; i++) {
            String code = "" + (char) ('A' + i / (26 * 26 * 26)) + (char) ('A' + i / (26 * 26) % 26) + (char) ('A' + i / 26 % 26) + (char) ('A' + i % 26);
            try {
                Character.UnicodeScript script = Character.UnicodeScript.forName(code);
                // The name of a script can have four letters too, and need not be its code.
                all.merge(script, "=" + code, (one, other) -> one.substring(1).equals(script.name()) ? other : one);
            } catch (IllegalArgumentException e) {
                // Not the code of a script.
            }
        }
        return all;
    }

    /** The names that Unicode has for blocks whose constant in Java has an older one. */
    private static final List<String> OTHER = List.of("GREEK AND COPTIC", "CYRILLIC SUPPLEMENT", "COMBINING DIACRITICAL MARKS FOR SYMBOLS");

    /** The names from which `Scripts.find` gets all that Java knows. */
    private static String blockNames(Character.UnicodeBlock block) {
        String id = block.toString(), names = id;
        // Each _ of the constant is a space or a hyphen in the name of Unicode.
        int[] places = IntStream.range(0, id.length()).filter(i -> id.charAt(i) == '_').toArray();
        for (int set = 0; set < 1 << places.length; set++) {
            StringBuilder name = new StringBuilder(id);
            for (int i = 0; i < places.length; i++) name.setCharAt(places[i], (set >> i & 1) == 0 ? ' ' : '-');
            if (is(name.toString(), block)) names = name.toString();
        }
        for (String other : OTHER) if (!other.equals(names) && is(other, block)) names += "=" + other;
        return names;
    }

    private static boolean is(String name, Character.UnicodeBlock block) {
        try {
            return Character.UnicodeBlock.forName(name) == block;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static void print(String comment, String name, List<String> names) {
        System.out.println("    /** " + comment + " */");
        System.out.print("    private static final String " + name + " = \"\"");
        String line = "";
        for (int i = 0; i < names.size(); i++) {
            String next = names.get(i) + (i + 1 < names.size() ? ";" : "");
            if (line.length() + next.length() > 100) {
                System.out.print("\n        + \"" + line + "\"");
                line = "";
            }
            line += next;
        }
        System.out.println("\n        + \"" + line + "\";");
    }

    /** Each run as two characters: its number and the 5 high bits of its length, and the other bits. */
    private static void runs(String name, IntFunction<Integer> numberOf) {
        System.out.println("    /** Runs of characters: 32 times the number and the high bits of the length, then its 16 low bits. */");
        System.out.print("    private static final String " + name + " = \"\"");
        int start = 0, count = 0;
        for (int c = 1; c <= END; c++) {
            if (c < END && numberOf.apply(c).equals(numberOf.apply(start))) continue;
            int length = c - start;
            if (count++ % 8 == 0) System.out.print((count == 1 ? "" : "\"") + "\n        + \"");
            for (int word : new int[] {numberOf.apply(start) << 5 | length >> 16, length & 0xFFFF}) {
                // javac reads these before it looks for the end of a string.
                System.out.print(word < 0x80 ? String.format("\\%03o", word) : String.format("\\u%04X", word));
            }
            start = c;
        }
        System.out.println("\";");
    }
}
