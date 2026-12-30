package java.util.zip;

import java.io.Closeable;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

public class ZipFile implements ZipConstants, Closeable {
    public static final int OPEN_READ = 0x1;
    public static final int OPEN_DELETE = 0x4;

    private final String name;
    private final ZipDirectory directory;
    private volatile boolean closed;

    public ZipFile(String name) throws IOException {
        this(new File(name), OPEN_READ);
    }

    public ZipFile(File file, int mode) throws IOException {
        this(file, mode, StandardCharsets.UTF_8);
    }

    public ZipFile(File file) throws ZipException, IOException {
        this(file, OPEN_READ);
    }

    public ZipFile(File file, int mode, Charset charset) throws IOException {
        if ((mode & OPEN_READ) == 0 || (mode & ~(OPEN_READ | OPEN_DELETE)) != 0) throw new IllegalArgumentException("Illegal mode: 0x" + Integer.toHexString(mode));
        name = file.getPath();
        Objects.requireNonNull(charset, "charset");
        directory = new ZipDirectory(file, charset);
        if ((mode & OPEN_DELETE) != 0) file.delete();
    }

    public ZipFile(String name, Charset charset) throws IOException {
        this(new File(name), OPEN_READ, charset);
    }

    public ZipFile(File file, Charset charset) throws IOException {
        this(file, OPEN_READ, charset);
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("zip file closed");
    }

    public String getComment() {
        synchronized (this) {
            ensureOpen();
            return directory.comment();
        }
    }

    public ZipEntry getEntry(String name) {
        Objects.requireNonNull(name, "name");
        synchronized (this) {
            ensureOpen();
            int at = directory.find(name, true);
            return at < 0 ? null : directory.entry(at);
        }
    }

    public InputStream getInputStream(ZipEntry entry) throws IOException {
        Objects.requireNonNull(entry, "entry");
        synchronized (this) {
            ensureOpen();
            int at = directory.find(entry.name, false);
            if (at < 0) return null;
            ZipEntry found = directory.entry(at);
            Bytes bytes = new Bytes(directory, directory.numbers(at));
            if (found.method == ZipEntry.STORED) return bytes;
            if (found.method != ZipEntry.DEFLATED) throw new ZipException("invalid compression method");
            long size = found.size + 2;
            return new Inflated(bytes, (int) (size > 65536 ? 65536 : size <= 0 ? 4096 : size));
        }
    }

    public String getName() {
        return name;
    }

    /** The entries in the order of the directory. */
    private static final class Entries implements Enumeration<ZipEntry>, Iterator<ZipEntry> {
        private final ZipFile file;
        private int next;

        Entries(ZipFile file) {
            file.ensureOpen();
            this.file = file;
        }

        public boolean hasMoreElements() {
            return hasNext();
        }

        public boolean hasNext() {
            return next < file.directory.count;
        }

        public ZipEntry nextElement() {
            return next();
        }

        public ZipEntry next() {
            synchronized (file) {
                file.ensureOpen();
                if (!hasNext()) throw new NoSuchElementException();
                return file.directory.entry(file.directory.places[next++]);
            }
        }

        public Iterator<ZipEntry> asIterator() {
            return this;
        }
    }

    public Enumeration<? extends ZipEntry> entries() {
        synchronized (this) {
            return new Entries(this);
        }
    }

    public Stream<? extends ZipEntry> stream() {
        synchronized (this) {
            ensureOpen();
            return StreamSupport.stream(Spliterators.spliteratorUnknownSize(new Entries(this),
                Spliterator.ORDERED | Spliterator.DISTINCT | Spliterator.IMMUTABLE | Spliterator.NONNULL), false);
        }
    }

    public int size() {
        synchronized (this) {
            ensureOpen();
            return directory.count;
        }
    }

    public void close() throws IOException {
        if (closed) return;
        closed = true;
        synchronized (this) {
            directory.close();
        }
    }

    /** The data of an entry as it stands in the file. */
    private static final class Bytes extends InputStream {
        private final ZipDirectory directory;
        /** Where the header of the entry stands, and then where the next byte does. */
        private long at;
        private boolean started;
        private boolean closed;
        private long left;
        final long size;

        Bytes(ZipDirectory directory, long[] numbers) {
            this.directory = directory;
            size = numbers[0];
            left = numbers[1];
            at = numbers[2];
        }

        private void start() throws ZipException, IOException {
            if (started) return;
            byte[] head = new byte[LOCHDR];
            directory.readFully(head, LOCHDR, at);
            if (ZipBytes.get(head, 0, 4) != LOCSIG) throw new ZipException("ZipFile invalid LOC header (bad signature)");
            at += LOCHDR + ZipBytes.get2(head, LOCNAM) + ZipBytes.get2(head, LOCEXT);
            started = true;
        }

        public int read(byte[] b, int off, int len) throws IOException {
            synchronized (directory) {
                if (directory.closed) throw new ZipException("ZipFile closed");
                start();
                if (left <= 0) return -1;
                if (len <= 0) return 0;
                len = directory.read(b, off, (int) Math.min(len, left), at);
                if (len > 0) {
                    at += len;
                    left -= len;
                }
                if (left == 0) close();
                return len;
            }
        }

        public int read() throws IOException {
            byte[] b = new byte[1];
            return read(b, 0, 1) == 1 ? b[0] & 255 : -1;
        }

        public long skip(long n) throws IOException {
            synchronized (directory) {
                if (directory.closed) {
                    if (started) return 0;
                    throw new ZipException("ZipFile closed");
                }
                start();
                if (n <= 0) return 0;
                n = Math.min(n, left);
                at += n;
                left -= n;
                if (left == 0) close();
                return n;
            }
        }

        public int available() {
            return (int) Math.min(directory.closed ? 0 : left, Integer.MAX_VALUE);
        }

        public void close() {
            if (closed) return;
            closed = true;
            left = 0;
        }
    }

    private static final class Inflated extends InflaterInputStream {
        private boolean closed, ended;

        Inflated(Bytes in, int size) {
            super(in, new Inflater(true), size);
            ownInflater = true;
        }

        /** The file closes the streams that read from it. */
        private void follow() throws IOException {
            if (((Bytes) in).directory.closed) close();
        }

        public int read(byte[] b, int off, int len) throws IOException {
            follow();
            return super.read(b, off, len);
        }

        public long skip(long n) throws IOException {
            follow();
            return super.skip(n);
        }

        public void close() throws IOException {
            if (closed) return;
            closed = true;
            super.close();
        }

        protected void fill() throws IOException {
            if (ended) throw new EOFException("Unexpected end of ZLIB input stream");
            len = in.read(buf, 0, buf.length);
            if (len == -1) {
                // Some data ends without the last byte.
                buf[0] = 0;
                len = 1;
                ended = true;
            }
            inf.setInput(buf, 0, len);
        }

        public int available() throws IOException {
            follow();
            if (closed) return 0;
            return (int) Math.min(((Bytes) in).size - inf.getBytesWritten(), Integer.MAX_VALUE);
        }
    }
}
