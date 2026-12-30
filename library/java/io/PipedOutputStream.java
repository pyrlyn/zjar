package java.io;

public class PipedOutputStream extends OutputStream {
    private PipedInputStream sink;

    public PipedOutputStream(PipedInputStream snk) throws IOException {
        connect(snk);
    }

    public PipedOutputStream() {
    }

    public synchronized void connect(PipedInputStream snk) throws IOException {
        if (snk == null) throw new NullPointerException();
        if (sink != null || snk.connected) throw new IOException("Already connected");
        sink = snk;
        snk.in = -1;
        snk.out = 0;
        snk.connected = true;
    }

    private PipedInputStream sink() throws IOException {
        if (sink == null) throw new IOException("Pipe not connected");
        return sink;
    }

    public void write(int b) throws IOException {
        sink().receive(b);
    }

    public void write(byte[] b, int off, int len) throws IOException {
        PipedInputStream to = sink();
        if (b == null) throw new NullPointerException();
        if (off < 0 || off > b.length || len < 0 || off + len > b.length || off + len < 0) throw new IndexOutOfBoundsException();
        if (len != 0) to.receive(b, off, len);
    }

    public synchronized void flush() throws IOException {
        if (sink == null) return;
        synchronized (sink) {
            sink.notifyAll();
        }
    }

    public void close() throws IOException {
        if (sink != null) sink.receivedLast();
    }
}
