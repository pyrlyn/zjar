package java.util.zip;

import java.io.EOFException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

public class InflaterInputStream extends FilterInputStream {
    protected Inflater inf;
    protected byte[] buf;
    protected int len;
    private boolean closed, atEnd;
    /** Whether the inflater was made here, and ends here. */
    boolean ownInflater;

    public InflaterInputStream(InputStream in, Inflater inf, int size) {
        super(in);
        if (in == null || inf == null) throw new NullPointerException();
        if (size <= 0) throw new IllegalArgumentException("buffer size <= 0");
        this.inf = inf;
        buf = new byte[size];
    }

    public InflaterInputStream(InputStream in, Inflater inf) {
        this(in, inf, 512);
    }

    public InflaterInputStream(InputStream in) {
        this(in, in == null ? null : new Inflater());
        ownInflater = true;
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("Stream closed");
    }

    public int read() throws IOException {
        ensureOpen();
        byte[] one = new byte[1];
        return read(one, 0, 1) == -1 ? -1 : one[0] & 255;
    }

    public int read(byte[] b, int off, int len) throws IOException {
        ensureOpen();
        if (b == null) throw new NullPointerException();
        if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
        if (len == 0) return 0;
        try {
            while (true) {
                int n = inf.inflate(b, off, len);
                if (n != 0) return n;
                if (inf.finished() || inf.needsDictionary()) {
                    atEnd = true;
                    return -1;
                }
                if (inf.needsInput()) fill();
            }
        } catch (DataFormatException e) {
            throw new ZipException(e.getMessage());
        }
    }

    public int available() throws IOException {
        ensureOpen();
        if (inf.finished()) atEnd = true;
        return atEnd ? 0 : 1;
    }

    public long skip(long n) throws IOException {
        if (n < 0) throw new IllegalArgumentException("negative skip length");
        ensureOpen();
        byte[] b = new byte[512];
        int most = (int) Math.min(n, Integer.MAX_VALUE), total = 0;
        while (total < most) {
            int count = read(b, 0, Math.min(most - total, b.length));
            if (count == -1) {
                atEnd = true;
                break;
            }
            total += count;
        }
        return total;
    }

    public void close() throws IOException {
        if (closed) return;
        if (ownInflater) inf.end();
        in.close();
        closed = true;
    }

    protected void fill() throws IOException {
        ensureOpen();
        len = in.read(buf, 0, buf.length);
        if (len == -1) throw new EOFException("Unexpected end of ZLIB input stream");
        inf.setInput(buf, 0, len);
    }

    public boolean markSupported() {
        return false;
    }

    public synchronized void mark(int readlimit) {
    }

    public synchronized void reset() throws IOException {
        throw new IOException("mark/reset not supported");
    }
}
