package java.util.zip;

import java.nio.ByteBuffer;
import java.nio.ReadOnlyBufferException;

public class Inflater {
    private final boolean nowrap;
    private Expander expander;
    private byte[] input = new byte[0];
    private int position, limit;
    /** The input is here if it is not an array. */
    private ByteBuffer buffer;
    private long read, written;
    private boolean finished, needsDictionary;

    public Inflater(boolean nowrap) {
        this.nowrap = nowrap;
        expander = new Expander(nowrap);
    }

    public Inflater() {
        this(false);
    }

    public void setInput(byte[] input, int off, int len) {
        if (off < 0 || len < 0 || off > input.length - len) throw new ArrayIndexOutOfBoundsException();
        synchronized (this) {
            this.input = input;
            position = off;
            limit = off + len;
            buffer = null;
        }
    }

    public void setInput(byte[] input) {
        setInput(input, 0, input.length);
    }

    public void setInput(ByteBuffer input) {
        if (input == null) throw new NullPointerException();
        synchronized (this) {
            buffer = input;
            this.input = null;
        }
    }

    public void setDictionary(byte[] dictionary, int off, int len) {
        if (off < 0 || len < 0 || off > dictionary.length - len) throw new ArrayIndexOutOfBoundsException();
        synchronized (this) {
            ensureOpen();
            if (!expander.dictionary(dictionary, off, len)) throw new IllegalArgumentException();
            needsDictionary = false;
        }
    }

    public void setDictionary(byte[] dictionary) {
        setDictionary(dictionary, 0, dictionary.length);
    }

    public void setDictionary(ByteBuffer dictionary) {
        synchronized (this) {
            int from = dictionary.position(), count = Math.max(dictionary.limit() - from, 0);
            ensureOpen();
            byte[] bytes = new byte[count];
            dictionary.duplicate().get(bytes);
            if (!expander.dictionary(bytes, 0, count)) throw new IllegalArgumentException();
            dictionary.position(from + count);
            needsDictionary = false;
        }
    }

    public int getRemaining() {
        synchronized (this) {
            return buffer == null ? limit - position : buffer.remaining();
        }
    }

    public boolean needsInput() {
        synchronized (this) {
            return buffer == null ? position == limit : !buffer.hasRemaining();
        }
    }

    public boolean needsDictionary() {
        synchronized (this) {
            return needsDictionary;
        }
    }

    public boolean finished() {
        synchronized (this) {
            return finished;
        }
    }

    public int inflate(byte[] output, int off, int len) throws DataFormatException {
        if (off < 0 || len < 0 || off > output.length - len) throw new ArrayIndexOutOfBoundsException();
        synchronized (this) {
            ensureOpen();
            return inflateMore(output, off, len);
        }
    }

    public int inflate(byte[] output) throws DataFormatException {
        return inflate(output, 0, output.length);
    }

    public int inflate(ByteBuffer output) throws DataFormatException {
        synchronized (this) {
            ensureOpen();
            if (output.isReadOnly()) throw new ReadOnlyBufferException();
            int total = 0;
            if (output.hasArray()) {
                int from = output.position();
                long before = written;
                try {
                    total = inflateMore(output.array(), output.arrayOffset() + from, output.remaining());
                } finally {
                    output.position(from + (int) (written - before));
                }
                return total;
            }
            byte[] part = new byte[Math.min(output.remaining(), 8192)];
            while (true) {
                int room = Math.min(output.remaining(), part.length);
                long before = written;
                int count;
                try {
                    count = inflateMore(part, 0, room);
                } finally {
                    output.put(part, 0, (int) (written - before));
                }
                total += count;
                if (count < room || !output.hasRemaining()) return total;
            }
        }
    }

    private int inflateMore(byte[] output, int off, int len) throws DataFormatException {
        int total = 0;
        while (true) {
            int from = position, to = limit, count;
            byte[] bytes = input;
            if (buffer != null) {
                count = Math.min(buffer.remaining(), 65536);
                if (buffer.hasArray()) {
                    bytes = buffer.array();
                    from = buffer.arrayOffset() + buffer.position();
                    count = buffer.remaining();
                } else {
                    bytes = new byte[count];
                    from = 0;
                    buffer.duplicate().get(bytes);
                }
                to = from + count;
            }
            int made = expander.run(bytes, from, to, output, off + total, len - total);
            int used = expander.position() - from;
            if (buffer != null) buffer.position(buffer.position() + used);
            else position += used;
            read += used;
            written += made;
            total += made;
            if (expander.wrong() != null) throw new DataFormatException(expander.wrong());
            finished = expander.done();
            needsDictionary = expander.needsDictionary();
            if (finished || needsDictionary || from + used < to || buffer == null || !buffer.hasRemaining()) return total;
        }
    }

    public int getAdler() {
        synchronized (this) {
            ensureOpen();
            return expander.check;
        }
    }

    public int getTotalIn() {
        return (int) getBytesRead();
    }

    public long getBytesRead() {
        synchronized (this) {
            ensureOpen();
            return read;
        }
    }

    public int getTotalOut() {
        return (int) getBytesWritten();
    }

    public long getBytesWritten() {
        synchronized (this) {
            ensureOpen();
            return written;
        }
    }

    public void reset() {
        synchronized (this) {
            ensureOpen();
            expander = new Expander(nowrap);
            input = new byte[0];
            buffer = null;
            finished = needsDictionary = false;
            position = limit = 0;
            read = written = 0;
        }
    }

    public void end() {
        synchronized (this) {
            expander = null;
            input = new byte[0];
            position = limit = 0;
            buffer = null;
        }
    }

    private void ensureOpen() {
        if (expander == null) throw new NullPointerException("Inflater has been closed");
    }
}
