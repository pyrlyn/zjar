package java.io;

public class PipedWriter extends Writer {
    private PipedReader sink;
    private boolean closed;

    public PipedWriter(PipedReader snk) throws IOException {
        connect(snk);
    }

    public PipedWriter() {
    }

    public synchronized void connect(PipedReader snk) throws IOException {
        if (snk == null) throw new NullPointerException();
        if (sink != null || snk.connected) throw new IOException("Already connected");
        if (snk.closedByReader || closed) throw new IOException("Pipe closed");
        sink = snk;
        snk.in = -1;
        snk.out = 0;
        snk.connected = true;
    }

    private PipedReader sink() throws IOException {
        if (sink == null) throw new IOException("Pipe not connected");
        return sink;
    }

    public void write(int c) throws IOException {
        sink().receive(c);
    }

    public void write(char[] cbuf, int off, int len) throws IOException {
        PipedReader to = sink();
        if ((off | len | off + len | cbuf.length - (off + len)) < 0) throw new IndexOutOfBoundsException();
        to.receive(cbuf, off, len);
    }

    public synchronized void flush() throws IOException {
        if (sink == null) return;
        if (sink.closedByReader || closed) throw new IOException("Pipe closed");
        synchronized (sink) {
            sink.notifyAll();
        }
    }

    public void close() throws IOException {
        closed = true;
        if (sink != null) sink.receivedLast();
    }
}
