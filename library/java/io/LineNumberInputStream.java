package java.io;

@Deprecated
public class LineNumberInputStream extends FilterInputStream {
    /** The byte after a \r that is not a \n, or -1. */
    private int pushBack = -1;
    private int lineNumber;
    private int markLineNumber;
    private int markPushBack = -1;

    public LineNumberInputStream(InputStream in) {
        super(in);
    }

    public int read() throws IOException {
        int b = pushBack;
        if (b != -1) pushBack = -1;
        else b = in.read();
        if (b == '\r') {
            pushBack = in.read();
            if (pushBack == '\n') pushBack = -1;
        }
        if (b != '\r' && b != '\n') return b;
        lineNumber++;
        return '\n';
    }

    public int read(byte[] b, int off, int len) throws IOException {
        if (b == null) throw new NullPointerException();
        if (off < 0 || off > b.length || len < 0 || off + len > b.length || off + len < 0) throw new IndexOutOfBoundsException();
        if (len == 0) return 0;
        int c = read();
        if (c == -1) return -1;
        b[off] = (byte) c;
        int count = 1;
        try {
            for (; count < len; count++) {
                c = read();
                if (c == -1) break;
                b[off + count] = (byte) c;
            }
        } catch (IOException e) {
            // The next call fails again.
        }
        return count;
    }

    public void setLineNumber(int lineNumber) {
        this.lineNumber = lineNumber;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public long skip(long n) throws IOException {
        if (n <= 0) return 0;
        byte[] some = new byte[2048];
        long left = n;
        while (left > 0) {
            int count = read(some, 0, (int) Math.min(some.length, left));
            if (count < 0) break;
            left -= count;
        }
        return n - left;
    }

    public int available() throws IOException {
        return pushBack == -1 ? super.available() / 2 : super.available() / 2 + 1;
    }

    public void mark(int readlimit) {
        markLineNumber = lineNumber;
        markPushBack = pushBack;
        in.mark(readlimit);
    }

    public void reset() throws IOException {
        lineNumber = markLineNumber;
        pushBack = markPushBack;
        in.reset();
    }
}
