package java.util.zip;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

public class DeflaterInputStream extends FilterInputStream {
    protected final Deflater def;
    protected final byte[] buf;
    private final boolean ownDeflater;
    private boolean atEnd;

    public DeflaterInputStream(InputStream in) {
        this(in, in == null ? null : new Deflater(), 512, true);
    }

    public DeflaterInputStream(InputStream in, Deflater defl) {
        this(in, defl, 512, false);
    }

    public DeflaterInputStream(InputStream in, Deflater defl, int bufLen) {
        this(in, defl, bufLen, false);
    }

    private DeflaterInputStream(InputStream in, Deflater defl, int bufLen, boolean ownDeflater) {
        super(in);
        if (in == null) throw new NullPointerException("Null input");
        if (defl == null) throw new NullPointerException("Null deflater");
        if (bufLen < 1) throw new IllegalArgumentException("Buffer size < 1");
        def = defl;
        buf = new byte[bufLen];
        this.ownDeflater = ownDeflater;
    }

    private void ensureOpen() throws IOException {
        if (in == null) throw new IOException("Stream closed");
    }

    public void close() throws IOException {
        if (in == null) return;
        try {
            if (ownDeflater) def.end();
            in.close();
        } finally {
            in = null;
        }
    }

    public int read() throws IOException {
        byte[] one = new byte[1];
        return read(one, 0, 1) <= 0 ? -1 : one[0] & 255;
    }

    public int read(byte[] b, int off, int len) throws IOException {
        ensureOpen();
        if (b == null) throw new NullPointerException("Null buffer for read");
        if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
        if (len == 0) return 0;
        int total = 0;
        while (len > 0 && !def.finished()) {
            if (def.needsInput()) {
                int n = in.read(buf, 0, buf.length);
                if (n < 0) def.finish();
                else if (n > 0) def.setInput(buf, 0, n);
            }
            int n = def.deflate(b, off, len);
            total += n;
            off += n;
            len -= n;
        }
        if (total > 0 || !def.finished()) return total;
        atEnd = true;
        return -1;
    }

    public long skip(long n) throws IOException {
        if (n < 0) throw new IllegalArgumentException("negative skip length");
        ensureOpen();
        byte[] skipped = new byte[512];
        int most = (int) Math.min(n, Integer.MAX_VALUE);
        long total = 0;
        while (most > 0) {
            int count = read(skipped, 0, Math.min(most, skipped.length));
            if (count > 0) {
                total += count;
                most -= count;
            }
            if (count < 0) break;
        }
        return total;
    }

    public int available() throws IOException {
        ensureOpen();
        return atEnd ? 0 : 1;
    }

    public boolean markSupported() {
        return false;
    }

    public void mark(int limit) {
    }

    public void reset() throws IOException {
        throw new IOException("mark/reset not supported");
    }
}
