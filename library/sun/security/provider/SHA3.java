package sun.security.provider;

/** FIPS 202. */
public final class SHA3 extends Digest {
    private static final long[] ADDED = {
        0x0000000000000001L, 0x0000000000008082L, 0x800000000000808AL, 0x8000000080008000L,
        0x000000000000808BL, 0x0000000080000001L, 0x8000000080008081L, 0x8000000000008009L,
        0x000000000000008AL, 0x0000000000000088L, 0x0000000080008009L, 0x000000008000000AL,
        0x000000008000808BL, 0x800000000000008BL, 0x8000000000008089L, 0x8000000000008003L,
        0x8000000000008002L, 0x8000000000000080L, 0x000000000000800AL, 0x800000008000000AL,
        0x8000000080008081L, 0x8000000000008080L, 0x0000000080000001L, 0x8000000080008008L
    };

    private long[] state = new long[25];
    private long[] row = new long[5];

    private final int rate;
    private final byte suffix;

    public SHA3(int bits) {
        this("SHA3-" + bits, bits / 8, 200 - bits / 4, 6);
    }

    /** SHAKE with this strength and twice as many bits of output. */
    public static SHA3 shake(int bits) {
        return new SHA3("SHAKE" + bits + "-" + 2 * bits, bits / 4, 200 - bits / 4, 31);
    }

    private SHA3(String name, int size, int rate, int suffix) {
        super(name, size, rate);
        this.rate = rate;
        this.suffix = (byte) suffix;
    }

    void restart() {
        for (int i = 0; i < 25; i++) state[i] = 0;
    }

    void add(byte[] bytes, int from) {
        addPart(bytes, from, rate);
        mix();
    }

    private void addPart(byte[] bytes, int from, int count) {
        for (int i = 0; i < count; i++) state[i >> 3] ^= (bytes[from + i] & 255L) << 8 * (i & 7);
    }

    void end(byte[] block, int used, long count, byte[] to, int at, int size) {
        block[used] = suffix;
        block[block.length - 1] |= (byte) 0x80;
        add(block, 0);
        for (int i = 0; i < size; i++) to[at + i] = (byte) (state[i >> 3] >> 8 * (i & 7));
    }

    private void mix() {
        long[] state = this.state, row = this.row;
        for (int round = 0; round < 24; round++) {
            for (int x = 0; x < 5; x++) row[x] = state[x] ^ state[x + 5] ^ state[x + 10] ^ state[x + 15] ^ state[x + 20];
            for (int x = 0; x < 5; x++) {
                long change = row[(x + 4) % 5] ^ Long.rotateLeft(row[(x + 1) % 5], 1);
                for (int y = 0; y < 25; y += 5) state[x + y] ^= change;
            }
            // Each word but the first one goes to the place of the next one and is turned by 1, 3, 6, 10 and so on.
            long moved = state[1];
            for (int i = 1, x = 1, y = 0; i < 25; i++) {
                int next = (2 * x + 3 * y) % 5;
                x = y;
                y = next;
                long word = state[x + 5 * y];
                state[x + 5 * y] = Long.rotateLeft(moved, i * (i + 1) / 2);
                moved = word;
            }
            for (int y = 0; y < 25; y += 5) {
                for (int x = 0; x < 5; x++) row[x] = state[x + y];
                for (int x = 0; x < 5; x++) state[x + y] = row[x] ^ ~row[(x + 1) % 5] & row[(x + 2) % 5];
            }
            state[0] ^= ADDED[round];
        }
    }

    public Object clone() throws CloneNotSupportedException {
        SHA3 copy = (SHA3) super.clone();
        copy.state = state.clone();
        copy.row = new long[5];
        return copy;
    }
}
