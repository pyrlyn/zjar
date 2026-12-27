package sun.security.provider;

/** SHA-1 of FIPS 180-4. */
public final class SHA extends Digest {
    private int a, b, c, d, e;
    private int[] words = new int[80];

    public SHA() {
        super("SHA-1", 20, 64);
        restart();
    }

    void restart() {
        a = 0x67452301;
        b = 0xEFCDAB89;
        c = 0x98BADCFE;
        d = 0x10325476;
        e = 0xC3D2E1F0;
    }

    void add(byte[] bytes, int from) {
        int[] words = this.words;
        for (int i = 0; i < 80; i++) {
            if (i < 16) {
                words[i] = bytes[from] << 24 | (bytes[from + 1] & 255) << 16 | (bytes[from + 2] & 255) << 8 | bytes[from + 3] & 255;
                from += 4;
            } else {
                words[i] = Integer.rotateLeft(words[i - 3] ^ words[i - 8] ^ words[i - 14] ^ words[i - 16], 1);
            }
        }
        int a = this.a, b = this.b, c = this.c, d = this.d, e = this.e;
        for (int i = 0; i < 80; i++) {
            int mixed = i < 20 ? (b & c | ~b & d) + 0x5A827999 : i < 40 ? (b ^ c ^ d) + 0x6ED9EBA1 : i < 60 ? (b & c | b & d | c & d) + 0x8F1BBCDC : (b ^ c ^ d) + 0xCA62C1D6;
            int next = Integer.rotateLeft(a, 5) + mixed + e + words[i];
            e = d;
            d = c;
            c = Integer.rotateLeft(b, 30);
            b = a;
            a = next;
        }
        this.a += a;
        this.b += b;
        this.c += c;
        this.d += d;
        this.e += e;
    }

    void end(byte[] block, int used, long count, byte[] to, int at, int size) {
        pad(block, used, 8, count, false);
        for (int i = 0; i < 20; i++) {
            int word = i < 4 ? a : i < 8 ? b : i < 12 ? c : i < 16 ? d : e;
            to[at + i] = (byte) (word >> 24 - 8 * (i & 3));
        }
    }

    public Object clone() throws CloneNotSupportedException {
        SHA copy = (SHA) super.clone();
        copy.words = new int[80];
        return copy;
    }
}
