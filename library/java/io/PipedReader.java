package java.io;

import java.util.Objects;

public class PipedReader extends Reader {
    char[] buffer;
    /** Where the next char goes. -1 if there is none. */
    int in = -1;
    /** Where the next one comes from. */
    int out = 0;
    boolean closedByWriter;
    boolean closedByReader;
    boolean connected;
    private Thread readSide;
    private Thread writeSide;

    public PipedReader(PipedWriter src) throws IOException {
        this(src, 1024);
    }

    public PipedReader(PipedWriter src, int pipeSize) throws IOException {
        this(pipeSize);
        connect(src);
    }

    public PipedReader() {
        this(1024);
    }

    public PipedReader(int pipeSize) {
        if (pipeSize <= 0) throw new IllegalArgumentException("Pipe size <= 0");
        buffer = new char[pipeSize];
    }

    public void connect(PipedWriter src) throws IOException {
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

    synchronized void receive(int c) throws IOException {
        checkWrite();
        writeSide = Thread.currentThread();
        awaitSpace();
        if (in < 0) {
            in = 0;
            out = 0;
        }
        buffer[in++] = (char) c;
        if (in >= buffer.length) in = 0;
    }

    synchronized void receive(char[] c, int off, int len) throws IOException {
        for (int i = 0; i < len; i++) receive(c[off + i]);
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
        int c = buffer[out++];
        if (out >= buffer.length) out = 0;
        if (in == out) in = -1;
        return c;
    }

    public synchronized int read(char[] cbuf, int off, int len) throws IOException {
        checkRead();
        Objects.checkFromIndexSize(off, len, cbuf.length);
        if (len == 0) return 0;
        // Only the first one waits.
        int first = read();
        if (first < 0) return -1;
        cbuf[off] = (char) first;
        int count = 1;
        while (in >= 0 && count < len) {
            int some = Math.min(len - count, (in > out ? in : buffer.length) - out);
            System.arraycopy(buffer, out, cbuf, off + count, some);
            out += some;
            count += some;
            if (out >= buffer.length) out = 0;
            if (in == out) in = -1;
        }
        return count;
    }

    public synchronized boolean ready() throws IOException {
        checkRead();
        return in >= 0;
    }

    public void close() throws IOException {
        in = -1;
        closedByReader = true;
    }
}
