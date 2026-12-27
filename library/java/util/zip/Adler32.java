package java.util.zip;

import java.nio.ByteBuffer;

/** RFC 1950. */
public class Adler32 implements Checksum {
    private static final int BASE = 65521;
    /** So many bytes cannot make the sums larger than an `int`. */
    private static final int MOST = 3800;

    private int state = 1;

    public Adler32() {
    }

    /** The check of these bytes after others with this one. */
    static int add(int state, byte[] b, int off, int len) {
        int one = state & 0xFFFF, two = state >>> 16;
        while (len > 0) {
            int count = Math.min(len, MOST);
            len -= count;
            for (int end = off + count; off < end; off++) {
                one += b[off] & 255;
                two += one;
            }
            one %= BASE;
            two %= BASE;
        }
        return two << 16 | one;
    }

    public void update(int b) {
        state = add(state, new byte[] {(byte) b}, 0, 1);
    }

    public void update(byte[] b, int off, int len) {
        if (b == null) throw new NullPointerException();
        if (off < 0 || len < 0 || off > b.length - len) throw new ArrayIndexOutOfBoundsException();
        state = add(state, b, off, len);
    }

    public void update(ByteBuffer buffer) {
        Checksum.super.update(buffer);
    }

    public void reset() {
        state = 1;
    }

    public long getValue() {
        return state & 0xFFFFFFFFL;
    }
}
