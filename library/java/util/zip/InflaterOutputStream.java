package java.util.zip;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;

public class InflaterOutputStream extends FilterOutputStream {
    protected final Inflater inf;
    protected final byte[] buf;
    private final boolean ownInflater;
    private boolean closed;

    public InflaterOutputStream(OutputStream out) {
        this(out, out == null ? null : new Inflater(), 512, true);
    }

    public InflaterOutputStream(OutputStream out, Inflater infl) {
        this(out, infl, 512, false);
    }

    public InflaterOutputStream(OutputStream out, Inflater infl, int bufLen) {
        this(out, infl, bufLen, false);
    }

    private InflaterOutputStream(OutputStream out, Inflater infl, int bufLen, boolean ownInflater) {
        super(out);
        if (out == null) throw new NullPointerException("Null output");
        if (infl == null) throw new NullPointerException("Null inflater");
        if (bufLen <= 0) throw new IllegalArgumentException("Buffer size < 1");
        inf = infl;
        buf = new byte[bufLen];
        this.ownInflater = ownInflater;
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("Stream closed");
    }

    public void close() throws IOException {
        if (closed) return;
        try {
            finish();
        } finally {
            out.close();
            closed = true;
        }
    }

    public void flush() throws IOException {
        ensureOpen();
        if (!inf.finished()) {
            try {
                while (!inf.finished() && !inf.needsInput()) {
                    int n = inf.inflate(buf, 0, buf.length);
                    if (n < 1) break;
                    out.write(buf, 0, n);
                }
                super.flush();
            } catch (DataFormatException e) {
                throw new ZipException(e.getMessage());
            }
        }
    }

    public void finish() throws IOException {
        ensureOpen();
        flush();
        if (ownInflater) inf.end();
    }

    public void write(int b) throws IOException {
        write(new byte[] {(byte) b}, 0, 1);
    }

    public void write(byte[] b, int off, int len) throws IOException {
        ensureOpen();
        if (b == null) throw new NullPointerException("Null buffer for read");
        if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
        if (len == 0) return;
        try {
            while (true) {
                if (inf.needsInput()) {
                    if (len < 1) return;
                    inf.setInput(b, off, len);
                    len = 0;
                }
                int n;
                do {
                    n = inf.inflate(buf, 0, buf.length);
                    if (n > 0) out.write(buf, 0, n);
                } while (n > 0);
                if (inf.finished()) return;
                if (inf.needsDictionary()) throw new ZipException("ZLIB dictionary missing");
            }
        } catch (DataFormatException e) {
            throw new ZipException(e.getMessage());
        }
    }
}
