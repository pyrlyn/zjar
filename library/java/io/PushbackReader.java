package java.io;

import java.util.Objects;

public class PushbackReader extends FilterReader {
    private char[] buf;
    private int pos;

    public PushbackReader(Reader in, int size) {
        super(in);
        if (size <= 0) throw new IllegalArgumentException("size <= 0");
        buf = new char[size];
        pos = size;
    }

    public PushbackReader(Reader in) {
        this(in, 1);
    }

    private void open() throws IOException {
        if (buf == null) throw new IOException("Stream closed");
    }

    public int read() throws IOException {
        synchronized (lock) {
            open();
            return pos < buf.length ? buf[pos++] : super.read();
        }
    }

    public int read(char[] cbuf, int off, int len) throws IOException {
        synchronized (lock) {
            open();
            Objects.checkFromIndexSize(off, len, cbuf.length);
            if (len == 0) return 0;
            try {
                int back = Math.min(buf.length - pos, len);
                if (back > 0) {
                    System.arraycopy(buf, pos, cbuf, off, back);
                    pos += back;
                    if (back == len) return len;
                }
                int more = super.read(cbuf, off + back, len - back);
                if (more == -1) return back == 0 ? -1 : back;
                return back + more;
            } catch (ArrayIndexOutOfBoundsException e) {
                throw new IndexOutOfBoundsException();
            }
        }
    }

    public void unread(int c) throws IOException {
        synchronized (lock) {
            open();
            if (pos == 0) throw new IOException("Pushback buffer overflow");
            buf[--pos] = (char) c;
        }
    }

    public void unread(char[] cbuf, int off, int len) throws IOException {
        synchronized (lock) {
            open();
            if (len > pos) throw new IOException("Pushback buffer overflow");
            pos -= len;
            System.arraycopy(cbuf, off, buf, pos, len);
        }
    }

    public void unread(char[] cbuf) throws IOException {
        unread(cbuf, 0, cbuf.length);
    }

    public boolean ready() throws IOException {
        synchronized (lock) {
            open();
            return pos < buf.length || super.ready();
        }
    }

    public void mark(int readAheadLimit) throws IOException {
        throw new IOException("mark/reset not supported");
    }

    public void reset() throws IOException {
        throw new IOException("mark/reset not supported");
    }

    public boolean markSupported() {
        return false;
    }

    public void close() throws IOException {
        synchronized (lock) {
            super.close();
            buf = null;
        }
    }

    public long skip(long n) throws IOException {
        if (n < 0) throw new IllegalArgumentException("skip value is negative");
        synchronized (lock) {
            open();
            int back = buf.length - pos;
            if (back > 0) {
                if (n <= back) {
                    pos += (int) n;
                    return n;
                }
                pos = buf.length;
                n -= back;
            }
            return back + super.skip(n);
        }
    }
}
