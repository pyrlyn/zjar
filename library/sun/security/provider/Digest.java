package sun.security.provider;

import java.security.DigestException;
import java.security.MessageDigestSpi;
import java.util.Arrays;

/** A digest that works on blocks. */
abstract class Digest extends MessageDigestSpi implements Cloneable {
    private final String algorithm;
    private final int size;
    private byte[] block;
    private int used;
    private long count;

    Digest(String algorithm, int size, int blockSize) {
        this.algorithm = algorithm;
        this.size = size;
        block = new byte[blockSize];
    }

    /** Takes a block of the bytes in. */
    abstract void add(byte[] bytes, int from);

    /** Takes the last block in, which holds this many bytes, writes the digest and starts again. */
    abstract void end(byte[] block, int used, long count, byte[] to, int at, int size);

    /** Starts again. */
    abstract void restart();

    protected final int engineGetDigestLength() {
        return size;
    }

    protected final void engineUpdate(byte input) {
        block[used++] = input;
        count++;
        if (used == block.length) {
            add(block, 0);
            used = 0;
        }
    }

    protected final void engineUpdate(byte[] input, int offset, int len) {
        if (len == 0) return;
        if (offset < 0 || len < 0 || offset > input.length - len) throw new ArrayIndexOutOfBoundsException();
        count += len;
        if (used > 0) {
            int part = Math.min(len, block.length - used);
            System.arraycopy(input, offset, block, used, part);
            used += part;
            offset += part;
            len -= part;
            if (used < block.length) return;
            add(block, 0);
        }
        for (; len >= block.length; len -= block.length) {
            add(input, offset);
            offset += block.length;
        }
        System.arraycopy(input, offset, block, 0, len);
        used = len;
    }

    protected final byte[] engineDigest() {
        byte[] digest = new byte[size];
        end(digest, 0);
        return digest;
    }

    protected final int engineDigest(byte[] buf, int offset, int len) throws DigestException {
        if (len < size) throw new DigestException("Length must be at least " + size + " for " + algorithm + "digests");
        if (offset < 0 || offset > buf.length - len) throw new DigestException("Buffer too short to store digest");
        end(buf, offset);
        return size;
    }

    private void end(byte[] to, int at) {
        Arrays.fill(block, used, block.length, (byte) 0);
        end(block, used, count, to, at, size);
        engineReset();
    }

    protected final void engineReset() {
        restart();
        Arrays.fill(block, (byte) 0);
        used = 0;
        count = 0;
    }

    /** The end of MD5, SHA-1 and SHA-2: a bit, zeros and the number of bits in the last 8 bytes. */
    final void pad(byte[] block, int used, int room, long count, boolean littleEndian) {
        block[used] = (byte) 0x80;
        if (used + 1 > block.length - room) {
            add(block, 0);
            Arrays.fill(block, (byte) 0);
        }
        long bits = count * 8;
        for (int i = 0; i < 8; i++) block[block.length - 1 - i] = (byte) (bits >> (littleEndian ? 56 - 8 * i : 8 * i));
        add(block, 0);
    }

    public Object clone() throws CloneNotSupportedException {
        Digest copy = (Digest) super.clone();
        copy.block = block.clone();
        return copy;
    }
}
