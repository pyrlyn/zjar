package java.io;

import java.nio.channels.FileChannel;
import sun.nio.ch.FileChannelImpl;

/** A program that does not close it has the file open until it ends. */
public class FileInputStream extends InputStream {
    private final FileDescriptor file;
    private FileChannel channel;

    public FileInputStream(String name) throws FileNotFoundException {
        this(name == null ? null : new File(name));
    }

    public FileInputStream(File file) throws FileNotFoundException {
        this.file = FileCalls.opened(file, FileCalls.READ);
    }

    public FileInputStream(FileDescriptor fdObj) {
        if (fdObj == null) throw new NullPointerException();
        file = fdObj;
    }

    public final FileDescriptor getFD() throws IOException {
        return file;
    }

    public FileChannel getChannel() {
        synchronized (file) {
            if (channel == null) {
                channel = FileChannelImpl.open(file.file, true, false, false);
                if (!file.valid()) closeChannel();
            }
            return channel;
        }
    }

    private void closeChannel() {
        try {
            channel.close();
        } catch (IOException e) {
            throw new Error(e);
        }
    }

    public int read() throws IOException {
        byte[] one = new byte[1];
        return FileCalls.done(FileCalls.read(file.open(), one, 0, 1)) == 0 ? -1 : one[0] & 0xFF;
    }

    public int read(byte[] b) throws IOException {
        return some(b, 0, b.length);
    }

    public int read(byte[] b, int off, int len) throws IOException {
        return some(b, off, len);
    }

    private int some(byte[] b, int off, int len) throws IOException {
        if (b == null) throw new NullPointerException();
        if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
        if (len == 0) return 0;
        int count = FileCalls.done(FileCalls.read(file.open(), b, off, len));
        return count == 0 ? -1 : count;
    }

    public byte[] readAllBytes() throws IOException {
        file.open();
        return super.readAllBytes();
    }

    public byte[] readNBytes(int len) throws IOException {
        return super.readNBytes(len);
    }

    public long skip(long n) throws IOException {
        long from = moved(0);
        return moved(n) - from;
    }

    private long moved(long by) throws IOException {
        return FileCalls.place(FileCalls.move(file.open(), by));
    }

    public int available() throws IOException {
        return FileCalls.done(FileCalls.available(file.open()));
    }

    public void close() throws IOException {
        if (channel != null) channel.close();
        file.close();
    }
}
