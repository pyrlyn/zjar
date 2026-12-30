package java.io;

import java.util.Enumeration;
import java.util.Vector;

public class SequenceInputStream extends InputStream {
    private final Enumeration<? extends InputStream> e;
    private InputStream in;

    public SequenceInputStream(Enumeration<? extends InputStream> e) {
        this.e = e;
        next();
    }

    public SequenceInputStream(InputStream s1, InputStream s2) {
        Vector<InputStream> both = new Vector<>(2);
        both.add(s1);
        both.add(s2);
        e = both.elements();
        next();
    }

    private void next() {
        in = null;
        if (e.hasMoreElements()) {
            in = e.nextElement();
            if (in == null) throw new NullPointerException();
        }
    }

    private void closeThis() throws IOException {
        if (in != null) in.close();
        next();
    }

    public int available() throws IOException {
        return in == null ? 0 : in.available();
    }

    public int read() throws IOException {
        while (in != null) {
            int b = in.read();
            if (b != -1) return b;
            closeThis();
        }
        return -1;
    }

    public int read(byte[] b, int off, int len) throws IOException {
        if (in == null) return -1;
        if (b == null) throw new NullPointerException();
        if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
        if (len == 0) return 0;
        do {
            int count = in.read(b, off, len);
            if (count > 0) return count;
            closeThis();
        } while (in != null);
        return -1;
    }

    public void close() throws IOException {
        IOException failed = null;
        while (in != null) {
            try {
                in.close();
            } catch (IOException e) {
                if (failed == null) failed = e;
                else failed.addSuppressed(e);
            }
            next();
        }
        if (failed != null) throw failed;
    }
}
