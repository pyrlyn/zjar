package sun.security.provider;

/** RFC 1321. */
public final class MD5 extends Digest {
    private static final byte[] SHIFTS = {7, 12, 17, 22, 5, 9, 14, 20, 4, 11, 16, 23, 6, 10, 15, 21};
    private static final int[] ADDED = new int[64];

    static {
        for (int i = 0; i < 64; i++) ADDED[i] = (int) (long) (Math.abs(StrictMath.sin(i + 1)) * (1L << 32));
    }

    private int a, b, c, d;

    public MD5() {
        super("MD5", 16, 64);
        restart();
    }

    /** The digest of these bytes. */
    public static byte[] of(byte[] input) {
        MD5 digest = new MD5();
        digest.engineUpdate(input, 0, input.length);
        return digest.engineDigest();
    }

    void restart() {
        a = 0x67452301;
        b = 0xEFCDAB89;
        c = 0x98BADCFE;
        d = 0x10325476;
    }

    void add(byte[] bytes, int from) {
        int a = this.a, b = this.b, c = this.c, d = this.d;
        for (int i = 0; i < 64; i++) {
            int round = i >> 4, mixed, word;
            if (round == 0) {
                mixed = b & c | ~b & d;
                word = i;
            } else if (round == 1) {
                mixed = d & b | ~d & c;
                word = 5 * i + 1;
            } else if (round == 2) {
                mixed = b ^ c ^ d;
                word = 3 * i + 5;
            } else {
                mixed = c ^ (b | ~d);
                word = 7 * i;
            }
            int at = from + (word & 15) * 4;
            int value = bytes[at] & 255 | (bytes[at + 1] & 255) << 8 | (bytes[at + 2] & 255) << 16 | bytes[at + 3] << 24;
            int next = b + Integer.rotateLeft(a + mixed + ADDED[i] + value, SHIFTS[round * 4 + (i & 3)]);
            a = d;
            d = c;
            c = b;
            b = next;
        }
        this.a += a;
        this.b += b;
        this.c += c;
        this.d += d;
    }

    void end(byte[] block, int used, long count, byte[] to, int at, int size) {
        pad(block, used, 8, count, true);
        for (int i = 0; i < 16; i++) {
            int word = i < 4 ? a : i < 8 ? b : i < 12 ? c : d;
            to[at + i] = (byte) (word >> 8 * (i & 3));
        }
    }
}
