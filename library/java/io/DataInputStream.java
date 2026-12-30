package java.io;

import java.util.Objects;

public class DataInputStream extends FilterInputStream implements DataInput {
    public DataInputStream(InputStream in) {
        super(in);
    }

    public final int read(byte[] b) throws IOException {
        return in.read(b, 0, b.length);
    }

    public final int read(byte[] b, int off, int len) throws IOException {
        return in.read(b, off, len);
    }

    public final void readFully(byte[] b) throws IOException {
        readFully(b, 0, b.length);
    }

    public final void readFully(byte[] b, int off, int len) throws IOException {
        Objects.checkFromIndexSize(off, len, b.length);
        int done = 0;
        while (done < len) {
            int count = in.read(b, off + done, len - done);
            if (count < 0) throw new EOFException();
            done += count;
        }
    }

    public final int skipBytes(int n) throws IOException {
        int total = 0;
        while (total < n) {
            int count = (int) in.skip(n - total);
            if (count <= 0) break;
            total += count;
        }
        return total;
    }

    private int next() throws IOException {
        int b = in.read();
        if (b < 0) throw new EOFException();
        return b;
    }

    public final boolean readBoolean() throws IOException {
        return next() != 0;
    }

    public final byte readByte() throws IOException {
        return (byte) next();
    }

    public final int readUnsignedByte() throws IOException {
        return next();
    }

    public final short readShort() throws IOException {
        return (short) readUnsignedShort();
    }

    public final int readUnsignedShort() throws IOException {
        InputStream in = this.in;
        int high = in.read();
        int low = in.read();
        if ((high | low) < 0) throw new EOFException();
        return high << 8 | low;
    }

    public final char readChar() throws IOException {
        return (char) readUnsignedShort();
    }

    public final int readInt() throws IOException {
        InputStream in = this.in;
        int a = in.read();
        int b = in.read();
        int c = in.read();
        int d = in.read();
        if ((a | b | c | d) < 0) throw new EOFException();
        return a << 24 | b << 16 | c << 8 | d;
    }

    public final long readLong() throws IOException {
        byte[] bytes = new byte[8];
        readFully(bytes, 0, 8);
        long value = 0;
        for (byte b : bytes) value = value << 8 | b & 0xFF;
        return value;
    }

    public final float readFloat() throws IOException {
        return Float.intBitsToFloat(readInt());
    }

    public final double readDouble() throws IOException {
        return Double.longBitsToDouble(readLong());
    }

    @Deprecated
    public final String readLine() throws IOException {
        StringBuilder line = new StringBuilder();
        int c = in.read();
        if (c < 0) return null;
        for (; c >= 0 && c != '\n'; c = in.read()) {
            if (c == '\r') {
                int after = in.read();
                if (after != '\n') {
                    if (in instanceof PushbackInputStream) {
                        ((PushbackInputStream) in).unread(after);
                    } else {
                        if (!(in instanceof Pushed)) in = new Pushed(in);
                        ((Pushed) in).after = after;
                    }
                }
                break;
            }
            line.append((char) c);
        }
        return line.toString();
    }

    public final String readUTF() throws IOException {
        return readUTF(this);
    }

    public static final String readUTF(DataInput in) throws IOException {
        return ModifiedUtf.read(in);
    }

    /** A `PushbackInputStream` with a final field: that one could be its own `in`. */
    private static final class Pushed extends InputStream {
        private final InputStream from;
        /** The byte that went back, or -1. */
        int after;
        private boolean closed;

        Pushed(InputStream from) {
            this.from = from;
        }

        private void open() throws IOException {
            if (closed) throw new IOException("Stream closed");
        }

        public int read() throws IOException {
            open();
            if (after < 0) return from.read();
            int b = after;
            after = -1;
            return b;
        }

        public int read(byte[] b, int off, int len) throws IOException {
            open();
            if (b == null) throw new NullPointerException();
            if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
            if (len == 0) return 0;
            if (after < 0) return from.read(b, off, len);
            b[off] = (byte) after;
            after = -1;
            int count = len == 1 ? 0 : from.read(b, off + 1, len - 1);
            return count < 0 ? 1 : count + 1;
        }

        public long skip(long n) throws IOException {
            open();
            if (after < 0 || n <= 0) return n <= 0 ? 0 : from.skip(n);
            after = -1;
            return n == 1 ? 1 : 1 + from.skip(n - 1);
        }

        public int available() throws IOException {
            open();
            return from.available() + (after < 0 ? 0 : 1);
        }

        public void close() throws IOException {
            closed = true;
            from.close();
        }
    }
}
