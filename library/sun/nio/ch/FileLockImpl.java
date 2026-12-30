package sun.nio.ch;

import java.io.IOException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.util.ArrayList;

/**
 * A lock of the system belongs to the program as a whole, so two of its own that overlap would be one. That is
 * what the list is for.
 */
public class FileLockImpl extends FileLock {
    private static final ArrayList<FileLockImpl> all = new ArrayList<>();

    private final OpenFile file;
    /** The disk and the number there. */
    private final long[] id;
    private volatile boolean invalid;

    private FileLockImpl(FileChannel channel, OpenFile file, long[] id, long position, long size, boolean shared) {
        super(channel, position, size, shared);
        this.file = file;
        this.id = id;
    }

    /** Null if another program has a lock there and this one does not wait. */
    static FileLock take(FileChannel channel, OpenFile file, int number, long position, long size, boolean shared, boolean waits) throws IOException {
        long[] id = new long[2];
        OpenFile.done(OpenFile.identity(number, id));
        FileLockImpl lock = new FileLockImpl(channel, file, id, position, size, shared);
        synchronized (all) {
            for (FileLockImpl other : all) {
                if (other.id[0] == id[0] && other.id[1] == id[1] && other.overlaps(position, size)) throw new OverlappingFileLockException();
            }
            all.add(lock);
        }
        boolean taken = false;
        try {
            taken = OpenFile.done(OpenFile.lock(number, position, size, shared ? 1 : 2, waits)) != 0;
        } finally {
            if (!taken) lock.forget();
        }
        return taken ? lock : null;
    }

    private void forget() {
        invalid = true;
        synchronized (all) {
            all.remove(this);
        }
    }

    /** The system gives the locks back when the channel closes its file. */
    static void closed(FileChannel channel) {
        synchronized (all) {
            for (int i = all.size() - 1; i >= 0; i--) {
                if (all.get(i).channel() == channel) all.remove(i).invalid = true;
            }
        }
    }

    public boolean isValid() {
        return !invalid;
    }

    public synchronized void release() throws IOException {
        if (!channel().isOpen()) throw new ClosedChannelException();
        if (invalid) return;
        OpenFile.done(OpenFile.lock(file.number, position(), size(), 0, false));
        forget();
    }
}
