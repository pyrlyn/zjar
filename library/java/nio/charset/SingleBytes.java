package java.nio.charset;

/** The characters of a charset with one byte for each. */
final class SingleBytes {
    /** By the byte, U+FFFD for none. */
    final char[] characters = new char[256];
    /** By the character: 256 more than the byte, or 0. The first index is its upper byte. */
    private final short[][] bytes = new short[256][];

    /** Reads what CharsetTables has. */
    SingleBytes(String table) {
        int same = table.charAt(0);
        for (int i = 0; i < 256; i++) {
            characters[i] = i < same ? (char) i : table.charAt(1 + i - same);
            if (characters[i] != '\uFFFD') set(characters[i], 256 + i);
        }
        for (int i = 257 - same; i < table.length(); i += 2) set(table.charAt(i), 256 + table.charAt(i + 1) & 0x1FF);
    }

    private void set(char c, int value) {
        if (bytes[c >> 8] == null) bytes[c >> 8] = new short[256];
        bytes[c >> 8][c & 0xFF] = (short) value;
    }

    /** The byte, or -1. */
    int byteOf(char c) {
        short[] row = bytes[c >> 8];
        return row == null || row[c & 0xFF] == 0 ? -1 : row[c & 0xFF] & 0xFF;
    }
}
