package java.util.zip;

import java.nio.ByteBuffer;
import java.nio.ReadOnlyBufferException;

public class Deflater {
    public static final int DEFLATED = 8;
    public static final int NO_COMPRESSION = 0;
    public static final int BEST_SPEED = 1;
    public static final int BEST_COMPRESSION = 9;
    public static final int DEFAULT_COMPRESSION = -1;
    public static final int FILTERED = 1;
    public static final int HUFFMAN_ONLY = 2;
    public static final int DEFAULT_STRATEGY = 0;
    public static final int NO_FLUSH = 0;
    public static final int SYNC_FLUSH = 2;
    public static final int FULL_FLUSH = 3;

    private final boolean nowrap;
    private int level, strategy;
    private boolean changed, finish, finished;
    private Compressor compressor;
    private byte[] input = new byte[0];
    private int position, limit;
    /** The input is here if it is not an array. */
    private ByteBuffer buffer;
    private long read, written;

    public Deflater(int level, boolean nowrap) {
        if (level < -1 || level > 9) throw new IllegalArgumentException();
        this.level = level;
        this.nowrap = nowrap;
        compressor = new Compressor(nowrap, level, 0);
    }

    public Deflater(int level) {
        this(level, false);
    }

    public Deflater() {
        this(-1, false);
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
            if (!compressor.dictionary(dictionary, off, len)) throw new IllegalArgumentException();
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
            if (!compressor.dictionary(bytes, 0, count)) throw new IllegalArgumentException();
            dictionary.position(from + count);
        }
    }

    public void setStrategy(int strategy) {
        if (strategy != DEFAULT_STRATEGY && strategy != FILTERED && strategy != HUFFMAN_ONLY) throw new IllegalArgumentException();
        synchronized (this) {
            if (this.strategy == strategy) return;
            this.strategy = strategy;
            changed = true;
        }
    }

    public void setLevel(int level) {
        if ((level < 0 || level > 9) && level != DEFAULT_COMPRESSION) throw new IllegalArgumentException("invalid compression level");
        synchronized (this) {
            if (this.level == level) return;
            this.level = level;
            changed = true;
        }
    }

    public boolean needsInput() {
        synchronized (this) {
            return buffer == null ? position == limit : !buffer.hasRemaining();
        }
    }

    public void finish() {
        synchronized (this) {
            finish = true;
        }
    }

    public boolean finished() {
        synchronized (this) {
            return finished;
        }
    }

    public int deflate(byte[] output, int off, int len) {
        return deflate(output, off, len, NO_FLUSH);
    }

    public int deflate(byte[] output) {
        return deflate(output, 0, output.length, NO_FLUSH);
    }

    public int deflate(ByteBuffer output) {
        return deflate(output, NO_FLUSH);
    }

    public int deflate(byte[] output, int off, int len, int flush) {
        if (off < 0 || len < 0 || off > output.length - len) throw new ArrayIndexOutOfBoundsException();
        if (flush != NO_FLUSH && flush != SYNC_FLUSH && flush != FULL_FLUSH) throw new IllegalArgumentException();
        synchronized (this) {
            ensureOpen();
            return deflateMore(output, off, len, flush);
        }
    }

    public int deflate(ByteBuffer output, int flush) {
        if (output.isReadOnly()) throw new ReadOnlyBufferException();
        if (flush != NO_FLUSH && flush != SYNC_FLUSH && flush != FULL_FLUSH) throw new IllegalArgumentException();
        synchronized (this) {
            ensureOpen();
            if (output.hasArray()) {
                int count = deflateMore(output.array(), output.arrayOffset() + output.position(), output.remaining(), flush);
                output.position(output.position() + count);
                return count;
            }
            byte[] bytes = new byte[output.remaining()];
            int count = deflateMore(bytes, 0, bytes.length, flush);
            output.put(bytes, 0, count);
            return count;
        }
    }

    private int deflateMore(byte[] output, int off, int len, int flush) {
        if (finish) flush = Compressor.FINISH;
        byte[] bytes = input;
        int from = position, to = limit;
        if (buffer != null) {
            int count = buffer.remaining();
            if (buffer.hasArray()) {
                bytes = buffer.array();
                from = buffer.arrayOffset() + buffer.position();
            } else {
                // No call takes more than the window holds and what makes the output full.
                boolean all = count <= 1 << 20;
                count = all ? count : 1 << 20;
                if (!all) flush = NO_FLUSH;
                bytes = new byte[count];
                from = 0;
                buffer.duplicate().get(bytes);
            }
            to = from + count;
        }
        if (changed) {
            if (compressor.change(level, strategy, bytes, from, to, output, off, len)) changed = false;
        } else if (compressor.run(flush, bytes, from, to, output, off, len)) {
            finished = true;
        }
        int used = compressor.position() - from, made = compressor.written() - off;
        if (buffer != null) buffer.position(buffer.position() + used);
        else position += used;
        read += used;
        written += made;
        return made;
    }

    public int getAdler() {
        synchronized (this) {
            ensureOpen();
            return compressor.check;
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
            compressor = new Compressor(nowrap, level, strategy);
            finish = finished = false;
            input = new byte[0];
            buffer = null;
            position = limit = 0;
            read = written = 0;
        }
    }

    public void end() {
        synchronized (this) {
            compressor = null;
            input = new byte[0];
            buffer = null;
            position = limit = 0;
        }
    }

    private void ensureOpen() {
        if (compressor == null) throw new NullPointerException("Deflater has been closed");
    }
}
