package java.io;

import jdk.internal.io.OpenFile;

/** Streams that have the same one are closed together. */
public final class FileDescriptor {
    public static final FileDescriptor in = new FileDescriptor(0);
    public static final FileDescriptor out = new FileDescriptor(1);
    public static final FileDescriptor err = new FileDescriptor(2);

    final OpenFile file;

    public FileDescriptor() {
        this(-1);
    }

    FileDescriptor(int number) {
        file = new OpenFile(number);
    }

    public boolean valid() {
        return file.number >= 0;
    }

    public void sync() throws SyncFailedException {
        if (FileCalls.sync(file.number) < 0) throw new SyncFailedException("sync failed");
    }

    int open() throws IOException {
        if (file.number < 0) throw new IOException("Stream Closed");
        return file.number;
    }

    void close() throws IOException {
        file.close();
    }
}
