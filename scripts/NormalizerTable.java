import java.text.Normalizer;
import java.text.Normalizer.Form;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * Prints library/java/text/NormalizerTable.java: what the characters of Unicode are made of, as Java 17 answers.
 *
 * <p>java scripts/NormalizerTable.java
 */
public final class NormalizerTable {
    /** Marks with the lowest and with a high class. */
    private static final int LOW = 0x334;
    private static final int HIGH = 0x301;

    public static void main(String[] args) {
        System.out.println("package java.text;");
        System.out.println();
        System.out.println("/**");
        System.out.println(" * What the characters are made of. Made by scripts/NormalizerTable.java from the answers of Java 17, which has the");
        System.out.println(" * characters of Unicode 13. Do not edit.");
        System.out.println(" */");
        System.out.println("final class NormalizerTable {");
        StringBuilder canonical = new StringBuilder();
        StringBuilder compatible = new StringBuilder();
        TreeMap<Long, Integer> pairs = new TreeMap<>();
        List<Integer> marks = new ArrayList<>();
        for (int c = 0; c <= Character.MAX_CODE_POINT; c++) {
            // Hangul is made by a rule.
            if (c >= 0xAC00 && c < 0xAC00 + 11172 || c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE) continue;
            String one = Character.toString(c);
            String parts = Normalizer.normalize(one, Form.NFD);
            if (!parts.equals(one)) {
                entry(canonical, one, parts);
                if (Normalizer.normalize(one, Form.NFC).equals(one)) {
                    int last = parts.codePointBefore(parts.length());
                    String first = Normalizer.normalize(parts.substring(0, parts.length() - Character.charCount(last)), Form.NFC);
                    if (first.codePointCount(0, first.length()) != 1 || !Normalizer.normalize(first + Character.toString(last), Form.NFC).equals(one)) throw new AssertionError(one);
                    pairs.put((long) first.codePointAt(0) << 32 | last, c);
                }
            } else if (swaps(c, LOW) || swaps(HIGH, c)) {
                marks.add(c);
            }
            String other = Normalizer.normalize(one, Form.NFKD);
            if (!other.equals(parts)) entry(compatible, one, other);
        }
        print("Characters and their parts: the character, the number of chars, the parts.", "CANONICAL", canonical);
        print("The same for the parts that only look or mean the same, where they differ.", "COMPATIBLE", compatible);
        StringBuilder all = new StringBuilder();
        for (var pair : pairs.entrySet()) all.appendCodePoint((int) (pair.getKey() >> 32)).appendCodePoint(pair.getKey().intValue()).appendCodePoint(pair.getValue());
        print("Two characters and the one that they make, in their order.", "PAIRS", all);
        marks.sort((a, b) -> swaps(a, b) ? 1 : swaps(b, a) ? -1 : a - b);
        all.setLength(0);
        for (int i = 0; i < marks.size(); i++) {
            // A new class begins.
            if (i > 0 && swaps(marks.get(i), marks.get(i - 1))) all.append('\0');
            all.appendCodePoint(marks.get(i));
        }
        print("The marks that can change places, in the order of their classes, with a NUL between two classes.", "MARKS", all);
        System.out.println();
        System.out.println("    private NormalizerTable() {}");
        System.out.println("}");
    }

    /** Whether `a` has a higher class than `b`, and both have one. */
    private static boolean swaps(int a, int b) {
        String text = Character.toString(a) + Character.toString(b);
        return a != b && Normalizer.normalize(text, Form.NFD).equals(Character.toString(b) + Character.toString(a));
    }

    private static void entry(StringBuilder to, String one, String parts) {
        to.append(one).append((char) parts.length()).append(parts);
    }

    private static void print(String comment, String name, CharSequence text) {
        System.out.println("    /** " + comment + " */");
        System.out.print("    static final String " + name + " = \"\"");
        for (int i = 0; i < text.length(); i += 18) {
            System.out.print("\n        + \"");
            for (int k = i; k < Math.min(i + 18, text.length()); k++) {
                char c = text.charAt(k);
                // javac reads these before it looks for the end of a string.
                System.out.print(c < 0x80 ? String.format("\\%03o", (int) c) : String.format("\\u%04X", (int) c));
            }
            System.out.print("\"");
        }
        System.out.println(";");
    }
}
