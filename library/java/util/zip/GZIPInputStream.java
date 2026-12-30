package java.util.zip;

import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;

/** RFC 1952, also of several files one after another. */
public class GZIPInputStream extends InflaterInputStream {
    public static final int GZIP_MAGIC = 0x8b1f;

    protected CRC32 crc = new CRC32();
    protected boolean eos;
    private boolean closed;

    public GZIPInputStream(InputStream in, int size) throws IOException {
        super(in, in == null ? null : new Inflater(true), size);
        ownInflater = true;
        readHead(in);
    }

    public GZIPInputStream(InputStream in) throws IOException {
        this(in, 512);
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("Stream closed");
    }

    public int read(byte[] buf, int off, int len) throws IOException {
        ensureOpen();
        while (!eos) {
            int n = super.read(buf, off, len);
            if (n != -1) {
                crc.update(buf, off, n);
                return n;
            }
            eos = readEnd();
        }
        return -1;
    }

    public void close() throws IOException {
        if (closed) return;
        super.close();
        eos = true;
        closed = true;
    }

    /** Returns the size of the header. */
    private int readHead(InputStream from) throws IOException {
        CheckedInputStream in = new CheckedInputStream(from, crc);
        crc.reset();
        if (readShort(in) != GZIP_MAGIC) throw new ZipException("Not in GZIP format");
        if (readByte(in) != 8) throw new ZipException("Unsupported compression method");
        int flags = readByte(in), size = 10;
        skip(in, 6);
        if ((flags & 4) != 0) {
            int more = readShort(in);
            skip(in, more);
            size += more + 2;
        }
        // A name and a comment
        for (int flag = 8; flag <= 16; flag *= 2) {
            if ((flags & flag) == 0) continue;
            do size++; while (readByte(in) != 0);
        }
        if ((flags & 2) != 0) {
            int check = (int) crc.getValue() & 0xffff;
            if (readShort(in) != check) throw new ZipException("Corrupt GZIP header");
            size += 2;
        }
        crc.reset();
        return size;
    }

    /** Reads what follows the data, and the header of the next file. Returns whether there is no next file. */
    private boolean readEnd() throws IOException {
        InputStream in = this.in;
        int left = inf.getRemaining();
        if (left > 0) in = new SequenceInputStream(new ByteArrayInputStream(buf, len - left, left), new Kept(in));
        if (readInt(in) != crc.getValue() || readInt(in) != (inf.getBytesWritten() & 0xffffffffL)) throw new ZipException("Corrupt GZIP trailer");
        int read = 8;
        try {
            read += readHead(in);
        } catch (IOException e) {
            return true;
        }
        inf.reset();
        if (left > read) inf.setInput(buf, len - left + read, left - read);
        return false;
    }

    /** The end of the bytes in the buffer does not close the stream after them. */
    private static final class Kept extends FilterInputStream {
        Kept(InputStream in) {
            super(in);
        }

        public void close() {
        }
    }

    private long readInt(InputStream in) throws IOException {
        long low = readShort(in);
        return (long) readShort(in) << 16 | low;
    }

    private int readShort(InputStream in) throws IOException {
        int low = readByte(in);
        return readByte(in) << 8 | low;
    }

    private int readByte(InputStream in) throws IOException {
        int b = in.read();
        if (b == -1) throw new EOFException();
        if (b < -1 || b > 255) throw new IOException(this.in.getClass().getName() + ".read() returned value out of range -1..255: " + b);
        return b;
    }

    private void skip(InputStream in, int count) throws IOException {
        byte[] skipped = new byte[128];
        while (count > 0) {
            int len = in.read(skipped, 0, Math.min(count, skipped.length));
            if (len == -1) throw new EOFException();
            count -= len;
        }
    }
}
