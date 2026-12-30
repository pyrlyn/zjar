package java.io;

public class PushbackInputStream extends FilterInputStream {
    protected byte[] buf;
    protected int pos;

    public PushbackInputStream(InputStream in, int size) {
        super(in);
        if (size <= 0) throw new IllegalArgumentException("size <= 0");
        buf = new byte[size];
        pos = size;
    }

    public PushbackInputStream(InputStream in) {
        this(in, 1);
    }

    private void open() throws IOException {
        if (in == null) throw new IOException("Stream closed");
    }

    public int read() throws IOException {
        open();
        return pos < buf.length ? buf[pos++] & 0xFF : super.read();
    }

    public int read(byte[] b, int off, int len) throws IOException {
        open();
        if (b == null) throw new NullPointerException();
        if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
        if (len == 0) return 0;
        int back = Math.min(buf.length - pos, len);
        if (back > 0) {
            System.arraycopy(buf, pos, b, off, back);
            pos += back;
            if (back == len) return len;
        } else {
            back = 0;
        }
        int more = super.read(b, off + back, len - back);
        if (more == -1) return back == 0 ? -1 : back;
        return back + more;
    }

    public void unread(int b) throws IOException {
        open();
        if (pos == 0) throw new IOException("Push back buffer is full");
        buf[--pos] = (byte) b;
    }

    public void unread(byte[] b, int off, int len) throws IOException {
        open();
        if (len > pos) throw new IOException("Push back buffer is full");
        pos -= len;
        System.arraycopy(b, off, buf, pos, len);
    }

    public void unread(byte[] b) throws IOException {
        unread(b, 0, b.length);
    }

    public int available() throws IOException {
        open();
        int back = buf.length - pos;
        int more = super.available();
        return back > Integer.MAX_VALUE - more ? Integer.MAX_VALUE : back + more;
    }

    public long skip(long n) throws IOException {
        open();
        if (n <= 0) return 0;
        long back = Math.min(buf.length - pos, n);
        if (back > 0) pos += (int) back;
        else back = 0;
        return n > back ? back + super.skip(n - back) : back;
    }

    public boolean markSupported() {
        return false;
    }

    public synchronized void mark(int readlimit) {
    }

    public synchronized void reset() throws IOException {
        throw new IOException("mark/reset not supported");
    }

    public synchronized void close() throws IOException {
        if (in == null) return;
        in.close();
        in = null;
        buf = null;
    }
}
