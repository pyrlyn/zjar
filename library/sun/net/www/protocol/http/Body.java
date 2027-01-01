package sun.net.www.protocol.http;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import sun.net.www.Fields;

/** The data of an answer. At its end the connection is free for the next request. */
final class Body extends InputStream {
    /** Instead of a length. */
    static final long UNTIL_THE_END = -1;
    static final long CHUNKS = -2;

    /** Null once nothing more comes. */
    private Link link;
    private final Fields answer;
    final boolean keep;
    private final boolean chunks;
    /** Of all, or of a chunk. */
    private long left;
    private boolean inChunk;
    private final boolean isEmpty;
    private boolean closed;

    Body(Link link, Fields answer, long length, boolean keep) {
        this.link = link;
        this.answer = answer;
        this.keep = keep && length != UNTIL_THE_END;
        chunks = length == CHUNKS;
        left = chunks ? 0 : length == UNTIL_THE_END ? Long.MAX_VALUE : length;
        isEmpty = length == 0;
        if (isEmpty) end(true);
    }

    private void end(boolean whole) {
        if (keep && whole) link.release();
        else link.close();
        link = null;
    }

    private String line() throws IOException {
        String line = Head.line(link.in);
        if (line == null) {
            end(false);
            throw new IOException("Premature EOF");
        }
        return line;
    }

    /** False after the last one. */
    private boolean nextChunk() throws IOException {
        if (inChunk) line();
        String size = line();
        int end = 0;
        while (end < size.length() && Character.digit(size.charAt(end), 16) >= 0) end++;
        try {
            left = Long.parseLong(size.substring(0, end), 16);
        } catch (NumberFormatException e) {
            end(false);
            throw new IOException("Bogus chunk size");
        }
        inChunk = true;
        if (left > 0) return true;
        Head.fields(link.in, answer);
        end(true);
        return false;
    }

    private void needOpen() throws IOException {
        if (closed) throw new IOException("stream is closed");
    }

    public synchronized int read() throws IOException {
        byte[] one = new byte[1];
        return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
    }

    public synchronized int read(byte[] b, int off, int len) throws IOException {
        needOpen();
        Objects.checkFromIndexSize(off, len, b.length);
        if (link == null) return -1;
        if (len == 0) return 0;
        if (chunks && left == 0 && !nextChunk()) return -1;
        int count = link.in.read(b, off, (int) Math.min(len, left));
        if (count < 0) {
            end(false);
            if (chunks) throw new IOException("Premature EOF");
            return -1;
        }
        left -= count;
        if (left == 0 && !chunks) end(true);
        return count;
    }

    public synchronized int available() throws IOException {
        return closed || link == null ? 0 : (int) Math.min(link.in.available(), left);
    }

    /** What is there already is read, so that the connection can be kept. */
    public synchronized void close() throws IOException {
        if (closed) return;
        try {
            byte[] rest = new byte[1024];
            while (link != null && link.in.available() > 0) read(rest, 0, rest.length);
        } catch (IOException e) {
            // Then it is not kept.
        }
        abandon();
    }

    /** Nothing was to be read, or nobody reads any more. */
    synchronized boolean isDone() {
        return closed || isEmpty;
    }

    synchronized boolean isClosed() {
        return closed;
    }

    synchronized void abandon() {
        closed = true;
        if (link != null) end(false);
    }
}
