import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CoderResult;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Prints library/java/nio/charset/CharsetTables.java: the characters of the charsets that need a table, from what Java
 * decodes and encodes. library/java/nio/charset/CharsetTable.java reads it.
 *
 * <p>java scripts/CharsetTables.java
 */
public final class CharsetTables {
    /**
     * Tables of two bytes: the name of a charset, after a slash the bytes before the two, then the table that it differs
     * from the least, and how the codes of that one are to be changed first: "shift" as Shift_JIS has the rows of EUC-JP,
     * "low" without the upper bit of each byte, "high" with it.
     */
    private static final String[][] PAIRS = {
        {"GB2312", ""}, {"GBK", "GB2312"}, {"x-mswin-936", "GBK"}, {"GB18030", "GBK"}, {"x-IBM1381", "GB2312"}, {"x-IBM1383", "GB2312"},
        {"EUC-KR", ""}, {"x-windows-949", "EUC-KR"}, {"x-IBM949", "EUC-KR"}, {"x-IBM949C", "x-IBM949"}, {"x-IBM970", "EUC-KR"}, {"x-Johab", ""},
        {"EUC-JP", ""}, {"x-euc-jp-linux", "EUC-JP"}, {"JIS_X0212-1990", ""}, {"EUC-JP/8F", "JIS_X0212-1990", "high"},
        {"x-eucJP-Open", "EUC-JP"}, {"x-eucJP-Open/8F", "EUC-JP/8F"}, {"x-IBM29626C", "x-eucJP-Open"}, {"x-IBM29626C/8F", ""},
        {"x-IBM33722", "EUC-JP"}, {"x-IBM33722/8F", "x-IBM29626C/8F"}, {"x-JIS0208", "EUC-JP", "low"},
        {"ISO-2022-JP/1B2442", "EUC-JP", "low"}, {"ISO-2022-JP-2/1B2442", "ISO-2022-JP/1B2442"}, {"ISO-2022-JP-2/1B242844", "JIS_X0212-1990"},
        {"x-windows-iso2022jp/1B2442", "x-eucJP-Open", "low"}, {"x-windows-50221/1B2442", "x-windows-iso2022jp/1B2442"},
        {"x-windows-50220/1B2442", "x-windows-50221/1B2442"}, {"x-windows-50221/1B242844", "ISO-2022-JP-2/1B242844"},
        {"x-windows-50220/1B242844", "x-windows-50221/1B242844"},
        {"Shift_JIS", "EUC-JP", "shift"}, {"windows-31j", "EUC-JP", "shift"}, {"x-PCK", "EUC-JP", "shift"}, {"x-IBM943", "windows-31j"},
        {"x-IBM943C", "x-IBM943"}, {"x-IBM942", "EUC-JP", "shift"}, {"x-IBM942C", "x-IBM942"}, {"x-SJIS_0213", "x-IBM29626C", "shift"},
        {"x-MS932_0213", "x-SJIS_0213"},
        {"Big5", ""}, {"x-Big5-Solaris", "Big5"}, {"x-windows-950", "Big5"}, {"x-IBM950", "Big5"}, {"x-IBM948", ""},
        {"Big5-HKSCS", "Big5"}, {"x-Big5-HKSCS-2001", "Big5-HKSCS"}, {"x-MS950-HKSCS", "Big5-HKSCS"}, {"x-MS950-HKSCS-XP", "x-MS950-HKSCS"},
        {"x-IBM300", ""}, {"x-IBM930/0E", "x-IBM300"}, {"x-IBM939/0E", "x-IBM930/0E"},
        {"x-IBM834", ""}, {"x-IBM933/0E", "x-IBM834"}, {"x-IBM1364/0E", "x-IBM933/0E"}, {"x-IBM935/0E", ""}, {"x-IBM937/0E", ""},
        {"x-EUC-TW", ""}, {"x-EUC-TW/8EA2", ""}, {"x-EUC-TW/8EA3", ""}, {"x-EUC-TW/8EA4", ""}, {"x-EUC-TW/8EA5", ""}, {"x-EUC-TW/8EA6", ""},
        {"x-EUC-TW/8EA7", ""}, {"x-EUC-TW/8EAF", ""},
        {"x-IBM964", "x-EUC-TW"}, {"x-IBM964/8EA2", "x-EUC-TW/8EA2"}, {"x-IBM964/8EAC", ""}, {"x-IBM964/8EAD", ""},
    };

    private static final StringBuilder out = new StringBuilder();

    public static void main(String[] args) {
        // First, because the first use of x-Big5-Solaris adds its characters to Big5 in Java 17.
        Map<String, int[]> tables = new LinkedHashMap<>();
        for (String[] it : PAIRS) tables.put(it[0], pairs(it[0]));
        out.append("package java.nio.charset;\n\n/**\n * The characters of charsets. Made by scripts/CharsetTables.java from what Java says. Do not edit.\n */\nfinal class CharsetTables {\n");
        out.append("    /** By the name: how many characters are as in ASCII, those that follow, then pairs of a character and its byte. */\n");
        out.append("    static String single(String name) {\n        switch (name) {\n");
        for (Charset charset : Charset.availableCharsets().values()) {
            boolean isSingle = charset.canEncode() && charset.newEncoder().maxBytesPerChar() == 1 && !charset.name().equals("US-ASCII") && !charset.name().equals("ISO-8859-1");
            if (isSingle || tables.containsKey(charset.name()) || tables.containsKey(charset.name() + "/0E")) entry(charset.name(), single(charset, isSingle));
        }
        out.append("            default: return null;\n        }\n    }\n\n");
        out.append("    /** By the name: the length of the name of the table that this one adds to, that name, how to change its codes, and runs of characters. */\n");
        out.append("    static String pairs(String name) {\n        switch (name) {\n");
        for (String[] it : PAIRS) {
            String how = it.length > 2 ? it[2] : "";
            int[] base = it[1].isEmpty() ? new int[65536] : moved(how, tables.get(it[1]));
            entry(it[0], (char) it[1].length() + it[1] + (how.isEmpty() ? '-' : how.charAt(0)) + runs(tables.get(it[0]), base));
        }
        out.append("            default: return null;\n        }\n    }\n\n");
        out.append("    /**\n     * By the name: 'f' if a character has the first of its codes, 'l' for the last, then the exceptions as a character\n"
            + "     * and its code or 0, after the character 0 those above U+20000. Those of the table that this one adds to come first.\n     */\n");
        out.append("    static String codes(String name) {\n        switch (name) {\n");
        Map<String, int[]> exceptions = new LinkedHashMap<>();
        for (String[] it : PAIRS) entry(it[0], codes(it[0], tables.get(it[0]), it.length > 2 ? null : exceptions.get(it[1]), exceptions));
        out.append("            default: return null;\n        }\n    }\n\n");
        out.append("    /**\n     * The characters up to U+FFFF with four bytes in GB18030, as runs: how many and the first one. Each other is the next\n"
            + "     * that has no two bytes and is no surrogate.\n     */\n    static String four() {\n        return \"\"");
        literal(four(tables.get("GB18030")));
        out.append("    }\n\n    private CharsetTables() {\n    }\n}\n");
        System.out.writeBytes(out.toString().getBytes(StandardCharsets.UTF_8));
        System.out.flush();
    }

    private static CoderResult decode(CharsetDecoder decoder, CharBuffer to, int... bytes) {
        byte[] in = new byte[bytes.length];
        for (int i = 0; i < in.length; i++) in[i] = (byte) bytes[i];
        return decoder.reset().decode(ByteBuffer.wrap(in), to.clear(), true);
    }

    private static String single(Charset charset, boolean isSingle) {
        char[] table = new char[256];
        CharsetDecoder decoder = charset.newDecoder();
        CharBuffer to = CharBuffer.allocate(4);
        for (int b = 0; b < 256; b++) table[b] = decode(decoder, to, b).isError() || to.position() == 0 ? '\uFFFD' : to.get(0);
        int same = 0;
        while (same < 256 && table[same] == same) same++;
        StringBuilder text = new StringBuilder().append((char) same).append(table, same, 256 - same);
        if (!isSingle) return text.toString();
        CharsetEncoder encoder = charset.newEncoder();
        for (int c = 0; c < 65536; c++) {
            if (Character.isSurrogate((char) c)) continue;
            int last = -1;
            for (int b = 0; b < 256; b++) if (table[b] == c && c != 0xFFFD) last = b;
            ByteBuffer bytes = ByteBuffer.allocate(4);
            boolean known = !encoder.reset().encode(CharBuffer.wrap(new char[] {(char) c}), bytes, true).isError();
            if (known ? (bytes.get(0) & 0xFF) != last : last >= 0) text.append((char) c).append((char) (known ? bytes.get(0) & 0xFF : 256));
        }
        return text.toString();
    }

    private static byte[] before(String spec) {
        String digits = spec.substring(spec.indexOf('/') < 0 ? spec.length() : spec.indexOf('/') + 1);
        byte[] bytes = new byte[digits.length() / 2];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) Integer.parseInt(digits.substring(2 * i, 2 * i + 2), 16);
        return bytes;
    }

    private static Charset charset(String spec) {
        return Charset.forName(spec.split("/")[0]);
    }

    /** The characters of two bytes, or 0. Of two characters the second has the upper 16 bits. */
    private static int[] pairs(String spec) {
        int[] table = new int[65536];
        CharsetDecoder decoder = charset(spec).newDecoder();
        CharBuffer to = CharBuffer.allocate(4);
        byte[] before = before(spec);
        byte[] bytes = Arrays.copyOf(before, before.length + 2);
        for (int i = 0; i < 65536; i++) {
            bytes[before.length] = (byte) (i >> 8);
            bytes[before.length + 1] = (byte) i;
            // A lead that is a character itself starts no pair.
            if (!decoder.reset().decode(ByteBuffer.wrap(bytes, 0, before.length + 1), to.clear(), false).isUnderflow() || to.position() > 0) continue;
            if (decoder.reset().decode(ByteBuffer.wrap(bytes), to.clear(), true).isError() || to.position() == 0) continue;
            int point = Character.codePointAt(to.array(), 0, to.position());
            table[i] = to.position() == Character.charCount(point) ? point : to.get(0) | to.get(1) << 16;
        }
        return table;
    }

    /** What codes a character has in Java other than the rule says. */
    private static String codes(String spec, int[] table, int[] base, Map<String, int[]> exceptions) {
        int[] java = new int[0x30000];
        byte[] before = before(spec);
        // Whether the same bytes can be characters alone.
        boolean mixed = before.length == 0 || spec.endsWith("/0E");
        CharsetEncoder encoder = charset(spec).newEncoder();
        for (int point = 1; point < java.length; point = point == 0xFFFF ? 0x20000 : point + 1) {
            if (point >= 0xD800 && point < 0xE000) continue;
            ByteBuffer bytes = ByteBuffer.allocate(20);
            if (encoder.reset().encode(CharBuffer.wrap(Character.toChars(point)), bytes, true).isError()) continue;
            encoder.flush(bytes);
            byte[] array = bytes.array();
            int size = bytes.position();
            if (size == 1 && mixed) java[point] = array[0] & 0xFF;
            else if (before.length == 0 ? size == 2 : size >= before.length + 2 && Arrays.equals(array, 0, before.length, before, 0, before.length)) {
                java[point] = (array[before.length] & 0xFF) << 8 | array[before.length + 1] & 0xFF;
            }
        }
        String best = null;
        int[] bestOwn = null;
        for (int way = 0; way < 4; way++) {
            boolean last = (way & 1) != 0;
            int[] now = new int[0x30000];
            for (int i = 0; i < 65536; i++) if (table[i] != 0 && table[i] < 0x30000 && (last || now[table[i]] == 0)) now[table[i]] = i;
            if (mixed) {
                CharBuffer to = CharBuffer.allocate(4);
                CharsetDecoder decoder = charset(spec).newDecoder();
                for (int b = 255; b > 0; b--) if (!decode(decoder, to, b).isError() && to.position() > 0) now[to.get(0)] = b;
            }
            int[] own = new int[0x30000];
            if ((way & 2) != 0) {
                if (base == null) continue;
                own = base.clone();
                for (int i = 0; i < own.length; i++) if (own[i] != 0) now[i] = own[i] - 1;
            }
            StringBuilder text = new StringBuilder().append(last ? (way & 2) != 0 ? 'L' : 'l' : (way & 2) != 0 ? 'F' : 'f');
            for (int i = 0; i < own.length; i++) {
                if (i == 0x20000) text.append('\0');
                if (now[i] == java[i]) continue;
                own[i] = java[i] + 1;
                text.append((char) i).append((char) java[i]);
            }
            if (best == null || text.length() < best.length()) {
                best = text.toString();
                bestOwn = own;
            }
        }
        exceptions.put(spec, bestOwn);
        return best;
    }

    /** The table with other codes. */
    private static int[] moved(String how, int[] table) {
        if (how.isEmpty()) return table;
        int[] result = new int[65536];
        for (int i = 0; i < 65536; i++) {
            int code = how.equals("shift") ? shifted(i) : how.equals("low") ? (i & 0x8080) == 0x8080 ? i & 0x7F7F : 0 : (i & 0x8080) == 0 ? i | 0x8080 : 0;
            if (table[i] != 0 && code != 0) result[code] = table[i];
        }
        return result;
    }

    private static int shifted(int code) {
        int row = (code >> 8) - 0xA1, cell = (code & 0xFF) - 0xA1;
        if (row < 0 || cell < 0) return 0;
        int place = (row & 1) * 94 + cell;
        return (row / 2 + (row < 62 ? 0x81 : 0xC1)) << 8 | place + (place < 63 ? 0x40 : 0x41);
    }

    /**
     * What differs, as runs: the first code, how many, and the characters. A run with 0x8000 in the number has only the
     * first character: each next one is the next that the other table has not. With 0x4000 the characters are above
     * U+20000, with 0x2000 each is two. A character 0 is one that is not there.
     */
    private static String runs(int[] table, int[] base) {
        BitSet used = new BitSet();
        for (int point : base) if (point < 0x30000) used.set(point);
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 65536;) {
            if (table[i] == base[i]) {
                i++;
                continue;
            }
            int kind = kind(table[i]);
            int next = kind == 0x2000 ? i + 1 : rising(table, base, used, i);
            if (next - i > 3) {
                text.append((char) i).append((char) (next - i | 0x8000 | kind)).append((char) table[i]);
                i = next;
                continue;
            }
            int start = i;
            while (i < 65536 && table[i] != base[i] && kind(table[i]) == kind && (kind == 0x2000 || rising(table, base, used, i) - i <= 3)) i++;
            text.append((char) start).append((char) (i - start | kind));
            for (int k = start; k < i; k++) {
                text.append((char) table[k]);
                if (kind == 0x2000) text.append((char) (table[k] >> 16));
            }
        }
        return text.toString();
    }

    private static int kind(int point) {
        if (point > 0xFFFF && point < 0x20000) throw new AssertionError();
        return point > 0x30000 ? 0x2000 : point > 0xFFFF ? 0x4000 : 0;
    }

    private static int rising(int[] table, int[] base, BitSet used, int at) {
        int next = at + 1;
        if (table[at] == 0 || table[at] >= 0x30000) return next;
        while (next < 65536 && table[next] != base[next] && table[next] == used.nextClearBit(table[next - 1] + 1)) next++;
        return next;
    }

    private static String four(int[] pairs) {
        BitSet used = new BitSet();
        for (int point : pairs) used.set(point);
        used.set(0xD800, 0xE000);
        CharsetDecoder decoder = Charset.forName("GB18030").newDecoder();
        CharBuffer to = CharBuffer.allocate(4);
        StringBuilder text = new StringBuilder();
        int count = 0;
        for (int n = 0, last = 0; n < 39420; n++) {
            if (decode(decoder, to, 0x81 + n / 12600, 0x30 + n / 1260 % 10, 0x81 + n / 10 % 126, 0x30 + n % 10).isError()) throw new AssertionError();
            char c = to.get(0);
            if (n == 0 || c != used.nextClearBit(last + 1)) {
                if (n > 0) text.insert(text.length() - 1, (char) count);
                text.append(c);
                count = 0;
            }
            count++;
            last = c;
        }
        return text.insert(text.length() - 1, (char) count).toString();
    }

    private static void entry(String name, String text) {
        out.append("            case \"").append(name).append("\": return \"\"");
        literal(text);
    }

    private static void literal(String text) {
        StringBuilder line = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (line.length() > 100) {
                out.append("\n                + \"").append(line).append('"');
                line.setLength(0);
            }
            if (c >= 0x4E00 && c < 0x9FA6 || c >= 0xAC00 && c < 0xD7A4) line.append(c);
            else line.append(c < 0x80 ? String.format("\\%03o", (int) c) : String.format("\\u%04x", (int) c));
        }
        out.append("\n                + \"").append(line).append("\";\n");
    }
}
