package sun.security.provider;

/** SHA-224 and SHA-256 of FIPS 180-4. */
public final class SHA2 extends Digest {
    private final boolean shorter;
    private int[] state = new int[8];
    private int[] words = new int[64];

    public SHA2(boolean shorter) {
        super(shorter ? "SHA-224" : "SHA-256", shorter ? 28 : 32, 64);
        this.shorter = shorter;
        restart();
    }

    /** The numbers are halves of those of the digests with 64 bits. */
    void restart() {
        for (int i = 0; i < 8; i++) state[i] = shorter ? (int) SHA5.START_384[i] : (int) (SHA5.START_512[i] >> 32);
    }

    void add(byte[] bytes, int from) {
        int[] words = this.words, state = this.state;
        long[] added = SHA5.ADDED;
        for (int i = 0; i < 64; i++) {
            if (i < 16) {
                words[i] = bytes[from] << 24 | (bytes[from + 1] & 255) << 16 | (bytes[from + 2] & 255) << 8 | bytes[from + 3] & 255;
                from += 4;
            } else {
                int x = words[i - 15], y = words[i - 2];
                words[i] = words[i - 16] + words[i - 7] + (Integer.rotateRight(x, 7) ^ Integer.rotateRight(x, 18) ^ x >>> 3)
                    + (Integer.rotateRight(y, 17) ^ Integer.rotateRight(y, 19) ^ y >>> 10);
            }
        }
        int a = state[0], b = state[1], c = state[2], d = state[3], e = state[4], f = state[5], g = state[6], h = state[7];
        for (int i = 0; i < 64; i++) {
            int one = h + (Integer.rotateRight(e, 6) ^ Integer.rotateRight(e, 11) ^ Integer.rotateRight(e, 25)) + (e & f ^ ~e & g) + (int) (added[i] >> 32) + words[i];
            int two = (Integer.rotateRight(a, 2) ^ Integer.rotateRight(a, 13) ^ Integer.rotateRight(a, 22)) + (a & b ^ a & c ^ b & c);
            h = g;
            g = f;
            f = e;
            e = d + one;
            d = c;
            c = b;
            b = a;
            a = one + two;
        }
        state[0] += a;
        state[1] += b;
        state[2] += c;
        state[3] += d;
        state[4] += e;
        state[5] += f;
        state[6] += g;
        state[7] += h;
    }

    void end(byte[] block, int used, long count, byte[] to, int at, int size) {
        pad(block, used, 8, count, false);
        for (int i = 0; i < size; i++) to[at + i] = (byte) (state[i >> 2] >> 24 - 8 * (i & 3));
    }

    public Object clone() throws CloneNotSupportedException {
        SHA2 copy = (SHA2) super.clone();
        copy.state = state.clone();
        copy.words = new int[64];
        return copy;
    }
}
