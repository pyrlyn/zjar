package java.io;

import java.util.Objects;

/** What `nullInputStream`, `nullOutputStream`, `nullReader` and `nullWriter` give. */
final class NullStreams {
    private NullStreams() {}

    private static void check(boolean closed) throws IOException {
        if (closed) throw new IOException("Stream closed");
    }

    static InputStream input() {
        return new InputStream() {
            private volatile boolean closed;

            public int available() throws IOException {
                check(closed);
                return 0;
            }

            public int read() throws IOException {
                check(closed);
                return -1;
            }

            public int read(byte[] b, int off, int len) throws IOException {
                Objects.checkFromIndexSize(off, len, b.length);
                if (len == 0) return 0;
                check(closed);
                return -1;
            }

            public byte[] readAllBytes() throws IOException {
                check(closed);
                return new byte[0];
            }

            public int readNBytes(byte[] b, int off, int len) throws IOException {
                Objects.checkFromIndexSize(off, len, b.length);
                check(closed);
                return 0;
            }

            public byte[] readNBytes(int len) throws IOException {
                if (len < 0) throw new IllegalArgumentException("len < 0");
                check(closed);
                return new byte[0];
            }

            public long skip(long n) throws IOException {
                check(closed);
                return 0;
            }

            public void skipNBytes(long n) throws IOException {
                check(closed);
                if (n > 0) throw new EOFException();
            }

            public long transferTo(OutputStream out) throws IOException {
                Objects.requireNonNull(out);
                check(closed);
                return 0;
            }

            public void close() throws IOException {
                closed = true;
            }
        };
    }

    static OutputStream output() {
        return new OutputStream() {
            private volatile boolean closed;

            public void write(int b) throws IOException {
                check(closed);
            }

            public void write(byte[] b, int off, int len) throws IOException {
                Objects.checkFromIndexSize(off, len, b.length);
                check(closed);
            }

            public void close() {
                closed = true;
            }
        };
    }

    static Reader reader() {
        return new Reader() {
            private volatile boolean closed;

            public int read() throws IOException {
                check(closed);
                return -1;
            }

            public int read(char[] cbuf, int off, int len) throws IOException {
                Objects.checkFromIndexSize(off, len, cbuf.length);
                check(closed);
                return len == 0 ? 0 : -1;
            }

            public boolean ready() throws IOException {
                check(closed);
                return false;
            }

            public long skip(long n) throws IOException {
                check(closed);
                return 0;
            }

            public long transferTo(Writer out) throws IOException {
                Objects.requireNonNull(out);
                check(closed);
                return 0;
            }

            public void close() {
                closed = true;
            }
        };
    }

    static Writer writer() {
        return new Writer() {
            private volatile boolean closed;

            public Writer append(char c) throws IOException {
                check(closed);
                return this;
            }

            public Writer append(CharSequence csq) throws IOException {
                check(closed);
                return this;
            }

            public Writer append(CharSequence csq, int start, int end) throws IOException {
                check(closed);
                if (csq != null) Objects.checkFromToIndex(start, end, csq.length());
                return this;
            }

            public void write(int c) throws IOException {
                check(closed);
            }

            public void write(char[] cbuf, int off, int len) throws IOException {
                Objects.checkFromIndexSize(off, len, cbuf.length);
                check(closed);
            }

            public void write(String str) throws IOException {
                Objects.requireNonNull(str);
                check(closed);
            }

            public void write(String str, int off, int len) throws IOException {
                Objects.checkFromIndexSize(off, len, str.length());
                check(closed);
            }

            public void flush() throws IOException {
                check(closed);
            }

            public void close() throws IOException {
                closed = true;
            }
        };
    }
}
