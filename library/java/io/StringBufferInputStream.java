package java.io;

/** The low eight bits of each char. */
@Deprecated
public class StringBufferInputStream extends InputStream {
    protected String buffer;
    protected int pos;
    protected int count;

    public StringBufferInputStream(String s) {
        buffer = s;
        count = s.length();
    }

    public synchronized int read() {
        return pos < count ? buffer.charAt(pos++) & 0xFF : -1;
    }

    public synchronized int read(byte[] b, int off, int len) {
        if (b == null) throw new NullPointerException();
        if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
        if (pos >= count) return -1;
        int some = Math.min(count - pos, len);
        for (int i = 0; i < some; i++) b[off + i] = (byte) buffer.charAt(pos++);
        return some;
    }

    public synchronized long skip(long n) {
        if (n < 0) return 0;
        long some = Math.min(n, count - pos);
        pos += (int) some;
        return some;
    }

    public synchronized int available() {
        return count - pos;
    }

    public synchronized void reset() {
        pos = 0;
    }
}
