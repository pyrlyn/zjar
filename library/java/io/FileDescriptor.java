package java.io;

/** Streams that have the same one are closed together. */
public final class FileDescriptor {
    public static final FileDescriptor in = new FileDescriptor(0);
    public static final FileDescriptor out = new FileDescriptor(1);
    public static final FileDescriptor err = new FileDescriptor(2);

    /** -1 if it is closed. */
    private int number;

    public FileDescriptor() {
        this(-1);
    }

    FileDescriptor(int number) {
        this.number = number;
    }

    public boolean valid() {
        return number >= 0;
    }

    public void sync() throws SyncFailedException {
        if (FileCalls.sync(number) < 0) throw new SyncFailedException("sync failed");
    }

    int open() throws IOException {
        if (number < 0) throw new IOException("Stream Closed");
        return number;
    }

    void close() throws IOException {
        int old = number;
        number = -1;
        if (old >= 0) FileCalls.done(FileCalls.close(old));
    }
}
