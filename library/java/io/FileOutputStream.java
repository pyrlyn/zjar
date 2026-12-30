package java.io;

/** Without a buffer: each call writes. */
public class FileOutputStream extends OutputStream {
    private final FileDescriptor file;

    public FileOutputStream(String name) throws FileNotFoundException {
        this(name == null ? null : new File(name), false);
    }

    public FileOutputStream(String name, boolean append) throws FileNotFoundException {
        this(name == null ? null : new File(name), append);
    }

    public FileOutputStream(File file) throws FileNotFoundException {
        this(file, false);
    }

    public FileOutputStream(File file, boolean append) throws FileNotFoundException {
        this.file = FileCalls.opened(file, append ? FileCalls.APPEND : FileCalls.WRITE);
    }

    public FileOutputStream(FileDescriptor fdObj) {
        if (fdObj == null) throw new NullPointerException();
        file = fdObj;
    }

    public final FileDescriptor getFD() throws IOException {
        return file;
    }

    public void write(int b) throws IOException {
        all(new byte[] {(byte) b}, 0, 1);
    }

    public void write(byte[] b) throws IOException {
        all(b, 0, b.length);
    }

    public void write(byte[] b, int off, int len) throws IOException {
        all(b, off, len);
    }

    private void all(byte[] b, int off, int len) throws IOException {
        if (b == null) throw new NullPointerException();
        if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
        if (len == 0) return;
        FileCalls.done(FileCalls.write(file.open(), b, off, len));
    }

    public void close() throws IOException {
        file.close();
    }
}
