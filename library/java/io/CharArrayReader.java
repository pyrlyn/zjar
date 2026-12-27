package java.io;

import java.util.Objects;

public class CharArrayReader extends Reader {
    protected char[] buf;
    protected int pos;
    protected int markedPos = 0;
    protected int count;

    public CharArrayReader(char[] buf) {
        this.buf = buf;
        count = buf.length;
    }

    public CharArrayReader(char[] buf, int offset, int length) {
        if (offset < 0 || offset > buf.length || length < 0 || offset + length < 0) throw new IllegalArgumentException();
        this.buf = buf;
        pos = offset;
        count = Math.min(offset + length, buf.length);
        markedPos = offset;
    }

    private void open() throws IOException {
        if (buf == null) throw new IOException("Stream closed");
    }

    public int read() throws IOException {
        synchronized (lock) {
            open();
            return pos >= count ? -1 : buf[pos++];
        }
    }

    public int read(char[] cbuf, int off, int len) throws IOException {
        synchronized (lock) {
            open();
            Objects.checkFromIndexSize(off, len, cbuf.length);
            if (pos >= count) return -1;
            int some = Math.min(len, count - pos);
            if (some <= 0) return 0;
            System.arraycopy(buf, pos, cbuf, off, some);
            pos += some;
            return some;
        }
    }

    public long skip(long n) throws IOException {
        synchronized (lock) {
            open();
            long some = Math.min(n, count - pos);
            if (some < 0) return 0;
            pos += (int) some;
            return some;
        }
    }

    public boolean ready() throws IOException {
        synchronized (lock) {
            open();
            return count - pos > 0;
        }
    }

    public boolean markSupported() {
        return true;
    }

    public void mark(int readAheadLimit) throws IOException {
        synchronized (lock) {
            open();
            markedPos = pos;
        }
    }

    public void reset() throws IOException {
        synchronized (lock) {
            open();
            pos = markedPos;
        }
    }

    public void close() {
        synchronized (lock) {
            buf = null;
        }
    }
}
