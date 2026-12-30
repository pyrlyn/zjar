package java.io;

public class PipedInputStream extends InputStream {
    protected static final int PIPE_SIZE = 1024;
    protected byte[] buffer;
    /** Where the next byte goes. -1 if there is none. */
    protected int in = -1;
    /** Where the next one comes from. */
    protected int out = 0;
    boolean closedByWriter;
    boolean closedByReader;
    boolean connected;
    private Thread readSide;
    private Thread writeSide;

    public PipedInputStream(PipedOutputStream src) throws IOException {
        this(src, 1024);
    }

    public PipedInputStream(PipedOutputStream src, int pipeSize) throws IOException {
        this(pipeSize);
        connect(src);
    }

    public PipedInputStream() {
        this(1024);
    }

    public PipedInputStream(int pipeSize) {
        if (pipeSize <= 0) throw new IllegalArgumentException("Pipe Size <= 0");
        buffer = new byte[pipeSize];
    }

    public void connect(PipedOutputStream src) throws IOException {
        src.connect(this);
    }

    private void checkWrite() throws IOException {
        if (!connected) throw new IOException("Pipe not connected");
        if (closedByWriter || closedByReader) throw new IOException("Pipe closed");
        if (readSide != null && !readSide.isAlive()) throw new IOException("Read end dead");
    }

    /** The other side looks once a second, as nobody tells it that a thread has ended. */
    private void await() throws InterruptedIOException {
        notifyAll();
        try {
            wait(1000);
        } catch (InterruptedException e) {
            throw new InterruptedIOException();
        }
    }

    private void awaitSpace() throws IOException {
        while (in == out) {
            checkWrite();
            await();
        }
    }

    protected synchronized void receive(int b) throws IOException {
        checkWrite();
        writeSide = Thread.currentThread();
        awaitSpace();
        if (in < 0) {
            in = 0;
            out = 0;
        }
        buffer[in++] = (byte) b;
        if (in >= buffer.length) in = 0;
    }

    synchronized void receive(byte[] b, int off, int len) throws IOException {
        checkWrite();
        writeSide = Thread.currentThread();
        while (len > 0) {
            awaitSpace();
            if (in < 0) {
                in = 0;
                out = 0;
            }
            int some = Math.min(len, (in < out ? out : buffer.length) - in);
            System.arraycopy(b, off, buffer, in, some);
            off += some;
            len -= some;
            in += some;
            if (in >= buffer.length) in = 0;
        }
    }

    synchronized void receivedLast() {
        closedByWriter = true;
        notifyAll();
    }

    private void checkRead() throws IOException {
        if (!connected) throw new IOException("Pipe not connected");
        if (closedByReader) throw new IOException("Pipe closed");
        if (writeSide != null && !writeSide.isAlive() && !closedByWriter && in < 0) throw new IOException("Write end dead");
    }

    public synchronized int read() throws IOException {
        checkRead();
        readSide = Thread.currentThread();
        int trials = 2;
        while (in < 0) {
            if (closedByWriter) return -1;
            if (writeSide != null && !writeSide.isAlive() && --trials < 0) throw new IOException("Pipe broken");
            await();
        }
        int b = buffer[out++] & 0xFF;
        if (out >= buffer.length) out = 0;
        if (in == out) in = -1;
        return b;
    }

    public synchronized int read(byte[] b, int off, int len) throws IOException {
        if (b == null) throw new NullPointerException();
        if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
        if (len == 0) return 0;
        // Only the first one waits.
        int first = read();
        if (first < 0) return -1;
        b[off] = (byte) first;
        int count = 1;
        while (in >= 0 && count < len) {
            int some = Math.min(len - count, (in > out ? in : buffer.length) - out);
            System.arraycopy(buffer, out, b, off + count, some);
            out += some;
            count += some;
            if (out >= buffer.length) out = 0;
            if (in == out) in = -1;
        }
        return count;
    }

    public synchronized int available() throws IOException {
        if (in < 0) return 0;
        return in > out ? in - out : in + buffer.length - out;
    }

    public void close() throws IOException {
        closedByReader = true;
        synchronized (this) {
            in = -1;
        }
    }
}
