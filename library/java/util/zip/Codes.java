package java.util.zip;

/** The numbers of RFC 1951 for lengths and distances. */
final class Codes {
    /** The bits that follow the codes of a length from 257 on. */
    static final byte[] LENGTH_BITS = {0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0};
    static final char[] LENGTHS = new char[29];
    static final byte[] DISTANCE_BITS = new byte[30];
    static final char[] DISTANCES = new char[30];
    /** The order in which the lengths of the codes for lengths of codes stand. */
    static final byte[] ORDER = {16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15};
    /** The lengths of the fixed codes, those of the literals and lengths first. */
    static final byte[] FIXED = new byte[288 + 32];

    static {
        for (int i = 0, next = 3; i < 28; i++) {
            LENGTHS[i] = (char) next;
            next += 1 << LENGTH_BITS[i];
        }
        LENGTHS[28] = 258;
        for (int i = 0, next = 1; i < 30; i++) {
            DISTANCE_BITS[i] = (byte) (i < 4 ? 0 : i / 2 - 1);
            DISTANCES[i] = (char) next;
            next += 1 << DISTANCE_BITS[i];
        }
        for (int i = 0; i < 320; i++) FIXED[i] = (byte) (i < 144 ? 8 : i < 256 ? 9 : i < 280 ? 7 : i < 288 ? 8 : 5);
    }

    private Codes() {
    }
}
