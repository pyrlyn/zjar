package java.util.zip;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;

public class DeflaterOutputStream extends FilterOutputStream {
    protected Deflater def;
    protected byte[] buf;
    private final boolean syncFlush;
    private boolean closed;
    /** Whether the deflater was made here, and ends here. */
    boolean ownDeflater;

    public DeflaterOutputStream(OutputStream out, Deflater def, int size, boolean syncFlush) {
        super(out);
        if (out == null || def == null) throw new NullPointerException();
        if (size <= 0) throw new IllegalArgumentException("buffer size <= 0");
        this.def = def;
        buf = new byte[size];
        this.syncFlush = syncFlush;
    }

    public DeflaterOutputStream(OutputStream out, Deflater def, int size) {
        this(out, def, size, false);
    }

    public DeflaterOutputStream(OutputStream out, Deflater def, boolean syncFlush) {
        this(out, def, 512, syncFlush);
    }

    public DeflaterOutputStream(OutputStream out, Deflater def) {
        this(out, def, 512, false);
    }

    public DeflaterOutputStream(OutputStream out, boolean syncFlush) {
        this(out, out == null ? null : new Deflater(), 512, syncFlush);
        ownDeflater = true;
    }

    public DeflaterOutputStream(OutputStream out) {
        this(out, false);
        ownDeflater = true;
    }

    public void write(int b) throws IOException {
        write(new byte[] {(byte) b}, 0, 1);
    }

    public void write(byte[] b, int off, int len) throws IOException {
        if (def.finished()) throw new IOException("write beyond end of stream");
        if (off < 0 || len < 0 || off > b.length - len) throw new IndexOutOfBoundsException();
        if (len == 0) return;
        def.setInput(b, off, len);
        while (!def.needsInput()) deflate();
    }

    public void finish() throws IOException {
        if (def.finished()) return;
        def.finish();
        while (!def.finished()) deflate();
    }

    public void close() throws IOException {
        if (closed) return;
        finish();
        if (ownDeflater) def.end();
        out.close();
        closed = true;
    }

    protected void deflate() throws IOException {
        int len = def.deflate(buf, 0, buf.length);
        if (len > 0) out.write(buf, 0, len);
    }

    public void flush() throws IOException {
        if (syncFlush && !def.finished()) {
            // A mark has up to 6 bytes. If it fills the buffer, another one follows, without end.
            byte[] to = buf.length < 7 ? new byte[512] : buf;
            int len;
            do {
                len = def.deflate(to, 0, to.length, Deflater.SYNC_FLUSH);
                if (len > 0) out.write(to, 0, len);
            } while (len == to.length);
        }
        out.flush();
    }
}
