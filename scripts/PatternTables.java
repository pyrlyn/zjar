import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntFunction;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * Prints library/sun/text/GroupTable.java: the scripts and blocks of Unicode as Java 17 knows them, with their names,
 * and what each character is in a grapheme.
 *
 * <p>java scripts/PatternTables.java
 */
public final class PatternTables {
    private static final int END = Character.MAX_CODE_POINT + 1;

    public static void main(String[] args) {
        System.out.println("package sun.text;");
        System.out.println();
        System.out.println("/**");
        System.out.println(" * The scripts, blocks and kinds of the characters. Made by scripts/PatternTables.java from the answers of Java 17, which has");
        System.out.println(" * the characters of Unicode 13. Do not edit.");
        System.out.println(" */");
        System.out.println("final class GroupTable {");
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

        runs("GRAPHEMES", PatternTables::graphemeKind);

        System.out.println();
        System.out.println("    private GroupTable() {}");
        System.out.println("}");
    }

    private static final Pattern GRAPHEME = Pattern.compile("\\X");

    /** Whether these characters are one grapheme. */
    private static boolean one(int... characters) {
        return GRAPHEME.matcher(new String(characters, 0, characters.length)).matches();
    }

    /** What a character is in a grapheme, in the order of the constants of `CharacterGroups`. */
    private static int graphemeKind(int c) {
        int mark = 0x300, joiner = 0x200D, picture = 0x1F600, first = 0x1100, vowel = 0x1161, last = 0x11A8;
        if (!one(c, mark)) return 1;
        if (one('a', c)) return one(picture, c, picture) ? 3 : 2;
        if (one(c, 'a')) return 4;
        if (one(c, c) && one(0x1F1E6, c)) return 5;
        if (one(picture, joiner, c)) return 6;
        if (one(c, first)) return 7;
        if (one(vowel, c)) return one(c, vowel) ? 8 : 9;
        return one(c, last) ? 10 : 0;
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

    /** The names from which `CharacterGroups` gets all that Java knows. */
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
        System.out.print("    static final String " + name + " = \"\"");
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
        System.out.print("    static final String " + name + " = \"\"");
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
