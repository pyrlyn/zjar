package java.nio.charset;

import java.util.BitSet;

/** The characters of a charset with two bytes for each, and their codes. */
final class PairBytes {
    /** By the first byte and the second one, 0 for none. Two characters have the second one in the upper 16 bits. */
    final int[][] characters = new int[256][];
    /** By the upper byte of the character, the last 256 for the plane that begins at U+20000. */
    private final char[][] codes = new char[512][];

    /** The codes of two characters, each after them, up to the first 0. */
    private final int[] twos = new int[64];

    /** Reads what CharsetTables has. The characters with one byte have no other code. */
    PairBytes(String name, char[] single) {
        read(name);
        String text = CharsetTables.codes(name);
        boolean last = text.charAt(0) == 'l' || text.charAt(0) == 'L';
        for (int lead = 0; lead < 256; lead++) {
            int[] row = characters[lead];
            if (row == null) continue;
            for (int i = 0; i < 256; i++) if (row[i] != 0 && row[i] < 0x30000 && (last || code(row[i]) == 0)) set(row[i], lead << 8 | i);
        }
        int count = 0;
        for (int lead = 0; lead < 256; lead++) {
            for (int i = 0; characters[lead] != null && i < 256; i++) {
                if (characters[lead][i] < 0x30000) continue;
                twos[count++] = characters[lead][i];
                twos[count++] = lead << 8 | i;
            }
        }
        if (single != null) for (int i = 255; i > 0; i--) if (single[i] != '\uFFFD') set(single[i], i);
        except(name);
    }

    private void read(String name) {
        String text = CharsetTables.pairs(name);
        int size = text.charAt(0);
        BitSet used = new BitSet();
        if (size > 0) {
            read(text.substring(1, 1 + size));
            if (text.charAt(1 + size) != '-') move(text.charAt(1 + size));
            for (int[] row : characters) if (row != null) for (int point : row) if (point < 0x30000) used.set(point);
        }
        for (int i = size + 2; i < text.length();) {
            int code = text.charAt(i++);
            int count = text.charAt(i++);
            int plane = (count & 0x4000) != 0 ? 0x20000 : 0;
            if ((count & 0x8000) != 0) {
                int point = plane | text.charAt(i++);
                for (count &= 0xFFF; count > 0; count--) {
                    put(code++, point);
                    point = used.nextClearBit(point + 1);
                }
                continue;
            }
            boolean two = (count & 0x2000) != 0;
            for (count &= 0xFFF; count > 0; count--) {
                int point = plane | text.charAt(i++);
                put(code++, two ? point | text.charAt(i++) << 16 : point);
            }
        }
    }

    private void put(int code, int point) {
        if (characters[code >> 8] == null) characters[code >> 8] = new int[256];
        characters[code >> 8][code & 0xFF] = point;
    }

    /** Gives the characters of 94 rows with 94 cells other codes, as scripts/CharsetTables.java says. */
    private void move(char how) {
        int[][] old = characters.clone();
        for (int i = 0; i < 256; i++) characters[i] = null;
        for (int lead = 0; lead < 256; lead++) {
            int[] row = old[lead];
            if (row == null) continue;
            for (int i = 0; i < 256; i++) {
                if (row[i] == 0) continue;
                int cell = i - 0xA1;
                int from = lead - 0xA1;
                if (how == 'l') {
                    if (lead >= 0x80 && i >= 0x80) put((lead << 8 | i) & 0x7F7F, row[i]);
                } else if (how == 'h') {
                    if (lead < 0x80 && i < 0x80) put(lead << 8 | i | 0x8080, row[i]);
                } else if (from >= 0 && cell >= 0) {
                    int place = (from & 1) * 94 + cell;
                    put(from / 2 + (from < 62 ? 0x81 : 0xC1) << 8 | place + (place < 63 ? 0x40 : 0x41), row[i]);
                }
            }
        }
    }

    /** Sets the codes that the rule does not give, first those of the other table where that is what they add to. */
    private void except(String name) {
        String text = CharsetTables.codes(name);
        if (text.charAt(0) < 'a') {
            String pairs = CharsetTables.pairs(name);
            except(pairs.substring(1, 1 + pairs.charAt(0)));
        }
        int plane = 0;
        for (int i = 1; i < text.length(); i += 2) {
            if (plane == 0 && text.charAt(i) == 0) {
                plane = 0x20000;
                i++;
            }
            if (i < text.length()) set(plane | text.charAt(i), text.charAt(i + 1));
        }
    }

    private static int place(int point) {
        return point > 0xFFFF ? point - 0x10000 >> 8 : point >> 8;
    }

    private void set(int point, int code) {
        int place = place(point);
        if (codes[place] == null) codes[place] = new char[256];
        codes[place][point & 0xFF] = (char) code;
    }

    /** The two bytes, or one, or 0 for none. */
    int code(int point) {
        if (point > 0xFFFF && (point < 0x20000 || point > 0x2FFFF)) return 0;
        char[] row = codes[place(point)];
        return row == null ? 0 : row[point & 0xFF];
    }

    /** Whether there is a code for this character and another one after it. */
    boolean isFirst(char c) {
        for (int i = 0; twos[i] != 0; i += 2) if ((char) twos[i] == c) return true;
        return false;
    }

    int codeOfTwo(char first, char second) {
        for (int i = 0; twos[i] != 0; i += 2) if (twos[i] == (first | second << 16)) return twos[i + 1];
        return 0;
    }

    /** The characters of the two bytes, or 0. */
    int at(int lead, int next) {
        int[] row = characters[lead];
        return row == null ? 0 : row[next];
    }
}
