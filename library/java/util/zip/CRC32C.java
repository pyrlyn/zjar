package java.util.zip;

import java.nio.ByteBuffer;

/** The check of iSCSI, RFC 3720. */
public final class CRC32C implements Checksum {
    private static final int[] TABLE = new int[256];

    static {
        for (int i = 0; i < 256; i++) {
            int value = i;
            for (int bit = 0; bit < 8; bit++) value = value >>> 1 ^ (0x82F63B78 & -(value & 1));
            TABLE[i] = value;
        }
    }

    /** All the bits are the other way round here. */
    private int state = -1;

    public CRC32C() {
    }

    public void update(int b) {
        state = state >>> 8 ^ TABLE[(state ^ b) & 255];
    }

    public void update(byte[] b, int off, int len) {
        if (b == null) throw new NullPointerException();
        if (off < 0 || len < 0 || off > b.length - len) throw new ArrayIndexOutOfBoundsException();
        int state = this.state;
        int[] table = TABLE;
        for (int end = off + len; off < end; off++) state = state >>> 8 ^ table[(state ^ b[off]) & 255];
        this.state = state;
    }

    public void update(ByteBuffer buffer) {
        Checksum.super.update(buffer);
    }

    public void reset() {
        state = -1;
    }

    public long getValue() {
        return ~state & 0xFFFFFFFFL;
    }
}
