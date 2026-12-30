package sun.nio.ch;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.ClosedByInterruptException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.FileLockInterruptionException;
import java.nio.channels.NonReadableChannelException;
import java.nio.channels.NonWritableChannelException;
import java.nio.channels.ReadableByteChannel;
import java.nio.channels.WritableByteChannel;
import java.util.Objects;

/** What a channel does with the file that it has, perhaps with a stream. */
public class FileChannelImpl extends FileChannel {
    private static final int SOME = 8192;

    private final OpenFile file;
    private final boolean readable;
    private final boolean writable;
    private final boolean append;
    private volatile boolean locked;

    private FileChannelImpl(OpenFile file, boolean readable, boolean writable, boolean append) {
        this.file = file;
        this.readable = readable;
        this.writable = writable;
        this.append = append;
    }

    public static FileChannel open(OpenFile file, boolean readable, boolean writable, boolean append) {
        return new FileChannelImpl(file, readable, writable, append);
    }

    protected void implCloseChannel() throws IOException {
        if (locked) FileLockImpl.closed(this);
        file.close();
    }

    private void checkOpen() throws IOException {
        if (!isOpen()) throw new ClosedChannelException();
    }

    /** The number of the file, for a call that an interrupt ends. */
    private int number() throws IOException {
        if (Thread.currentThread().isInterrupted()) {
            close();
            throw new ClosedByInterruptException();
        }
        if (file.number < 0) throw new ClosedChannelException();
        return file.number;
    }

    private void checkReadable() throws IOException {
        checkOpen();
        if (!readable) throw new NonReadableChannelException();
    }

    private void checkWritable() throws IOException {
        checkOpen();
        if (!writable) throw new NonWritableChannelException();
    }

    /** Reads where the file is if `at` is -1. */
    private int some(ByteBuffer dst, long at) throws IOException {
        int number = number();
        if (dst.isReadOnly()) throw new IllegalArgumentException("Read-only buffer");
        int length = dst.remaining();
        if (length == 0) return 0;
        boolean direct = dst.hasArray();
        byte[] bytes = direct ? dst.array() : new byte[length];
        int from = direct ? dst.arrayOffset() + dst.position() : 0;
        int count = (int) OpenFile.done(at < 0 ? OpenFile.read(number, bytes, from, length) : OpenFile.readAt(number, bytes, from, length, at));
        if (count == 0) return -1;
        if (direct) dst.position(dst.position() + count);
        else dst.put(bytes, 0, count);
        return count;
    }

    private int all(ByteBuffer src, long at) throws IOException {
        int number = number();
        int length = src.remaining();
        if (length == 0) return 0;
        boolean direct = src.hasArray();
        byte[] bytes = direct ? src.array() : new byte[length];
        int from = direct ? src.arrayOffset() + src.position() : 0;
        if (!direct) src.duplicate().get(bytes);
        OpenFile.done(at < 0 ? OpenFile.write(number, bytes, from, length) : OpenFile.writeAt(number, bytes, from, length, at));
        src.position(src.position() + length);
        return length;
    }

    public synchronized int read(ByteBuffer dst) throws IOException {
        checkReadable();
        return some(dst, -1);
    }

    public synchronized long read(ByteBuffer[] dsts, int offset, int length) throws IOException {
        Objects.checkFromIndexSize(offset, length, dsts.length);
        checkReadable();
        for (int i = offset; i < offset + length; i++) {
            if (dsts[i].isReadOnly()) throw new IllegalArgumentException("Read-only buffer");
        }
        long total = 0;
        for (int i = offset; i < offset + length; i++) {
            int wanted = dsts[i].remaining();
            int count = some(dsts[i], -1);
            if (count < 0) return total == 0 ? -1 : total;
            total += count;
            if (count < wanted) break;
        }
        return total;
    }

    public synchronized int write(ByteBuffer src) throws IOException {
        checkWritable();
        return all(src, -1);
    }

    public synchronized long write(ByteBuffer[] srcs, int offset, int length) throws IOException {
        Objects.checkFromIndexSize(offset, length, srcs.length);
        checkWritable();
        long total = 0;
        for (int i = offset; i < offset + length; i++) total += all(srcs[i], -1);
        return total;
    }

    public synchronized long position() throws IOException {
        checkOpen();
        int number = number();
        return OpenFile.done(append ? OpenFile.length(number) : OpenFile.move(number, 0));
    }

    public synchronized FileChannel position(long newPosition) throws IOException {
        checkOpen();
        if (newPosition < 0) throw new IllegalArgumentException();
        OpenFile.done(OpenFile.seek(number(), newPosition));
        return this;
    }

    public synchronized long size() throws IOException {
        checkOpen();
        return OpenFile.done(OpenFile.length(number()));
    }

    public synchronized FileChannel truncate(long size) throws IOException {
        checkOpen();
        if (size < 0) throw new IllegalArgumentException("Negative size");
        if (!writable) throw new NonWritableChannelException();
        int number = number();
        long at = OpenFile.done(OpenFile.move(number, 0));
        if (size < OpenFile.done(OpenFile.length(number))) OpenFile.done(OpenFile.setLength(number, size));
        if (at > size) OpenFile.done(OpenFile.seek(number, size));
        return this;
    }

    public void force(boolean metaData) throws IOException {
        checkOpen();
        OpenFile.done(OpenFile.sync(number()));
    }

    public long transferTo(long position, long count, WritableByteChannel target) throws IOException {
        checkOpen();
        if (!target.isOpen()) throw new ClosedChannelException();
        if (!readable) throw new NonReadableChannelException();
        if (target instanceof FileChannelImpl && !((FileChannelImpl) target).writable) throw new NonWritableChannelException();
        if (position < 0 || count < 0) throw new IllegalArgumentException();
        long rest = size() - position;
        if (rest < 0) return 0;
        long wanted = Math.min(Math.min(count, Integer.MAX_VALUE), rest);
        long done = 0;
        ByteBuffer some = ByteBuffer.allocate((int) Math.min(wanted, SOME));
        while (done < wanted) {
            some.clear();
            some.limit((int) Math.min(wanted - done, SOME));
            if (some(some, position + done) <= 0) break;
            some.flip();
            int size = some.remaining();
            int written = target.write(some);
            done += written;
            if (written != size) break;
        }
        return done;
    }

    public long transferFrom(ReadableByteChannel src, long position, long count) throws IOException {
        checkOpen();
        if (!src.isOpen()) throw new ClosedChannelException();
        if (!writable) throw new NonWritableChannelException();
        if (position < 0 || count < 0) throw new IllegalArgumentException();
        if (position > size()) return 0;
        if (src instanceof FileChannelImpl && !((FileChannelImpl) src).readable) throw new NonReadableChannelException();
        long done = 0;
        ByteBuffer some = ByteBuffer.allocate((int) Math.min(count, SOME));
        while (done < count) {
            some.clear();
            some.limit((int) Math.min(count - done, SOME));
            int size = src.read(some);
            if (size <= 0) break;
            some.flip();
            done += all(some, position + done);
        }
        return done;
    }

    public int read(ByteBuffer dst, long position) throws IOException {
        if (dst == null) throw new NullPointerException();
        if (position < 0) throw new IllegalArgumentException("Negative position");
        checkReadable();
        return some(dst, position);
    }

    public int write(ByteBuffer src, long position) throws IOException {
        if (src == null) throw new NullPointerException();
        if (position < 0) throw new IllegalArgumentException("Negative position");
        checkWritable();
        return all(src, position);
    }

    private FileLock lock(long position, long size, boolean shared, boolean waits) throws IOException {
        checkOpen();
        if (shared && !readable) throw new NonReadableChannelException();
        if (!shared && !writable) throw new NonWritableChannelException();
        int number = waits ? number() : file.number;
        locked = true;
        return FileLockImpl.take(this, file, number, position, size, shared, waits);
    }

    public FileLock lock(long position, long size, boolean shared) throws IOException {
        try {
            return lock(position, size, shared, true);
        } catch (ClosedByInterruptException e) {
            throw new FileLockInterruptionException();
        }
    }

    public FileLock tryLock(long position, long size, boolean shared) throws IOException {
        return lock(position, size, shared, false);
    }
}
