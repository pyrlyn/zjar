package java.nio.charset;

import java.util.BitSet;

/** The characters of GB18030: one byte as in ASCII, two bytes, and four for all others. */
final class FourBytes {
    /** How many codes of four bytes there are for characters up to U+FFFF. */
    static final int COUNT = 39420;
    /** The place of the first character above U+FFFF. */
    static final int HIGH = 189000;

    final PairBytes pairs = new PairBytes("GB18030", null);
    final char[] characters = new char[COUNT];
    private final char[] places = new char[0x10000];

    FourBytes() {
        BitSet used = new BitSet();
        for (int[] row : pairs.characters) if (row != null) for (int point : row) used.set(point);
        used.set(0xD800, 0xE000);
        String text = CharsetTables.four();
        for (int i = 0, n = 0; i < text.length(); i += 2) {
            int point = text.charAt(i + 1);
            for (int count = text.charAt(i); count > 0; count--) {
                places[point] = (char) n;
                characters[n++] = (char) point;
                point = used.nextClearBit(point + 1);
            }
        }
    }

    /** The place in the order of the four bytes. */
    int placeOf(int point) {
        return point > 0xFFFF ? point - 0x10000 + HIGH : places[point];
    }
}
