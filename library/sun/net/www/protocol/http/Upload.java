package sun.net.www.protocol.http;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** The data of a request. */
abstract class Upload extends OutputStream {
    boolean closed;

    public void write(int b) throws IOException {
        write(new byte[] {(byte) b}, 0, 1);
    }

    /** Before the answer is read. */
    abstract void finish() throws IOException;

    /** Kept until the request is sent, and for another one. */
    static final class Kept extends Upload {
        final ByteArrayOutputStream data = new ByteArrayOutputStream();

        public synchronized void write(byte[] b, int off, int len) {
            if (!closed) data.write(b, off, len);
        }

        public void close() {
            closed = true;
        }

        void finish() {
            closed = true;
        }
    }

    /** Sent at once. */
    private abstract static class Sent extends Upload {
        final Link link;

        Sent(Link link) {
            this.link = link;
        }

        void needOpen(byte[] b, int off, int len) throws IOException {
            if (closed) throw new IOException("Stream is closed");
            Objects.checkFromIndexSize(off, len, b.length);
        }
    }

    /** As many bytes as were promised. */
    static final class Fixed extends Sent {
        private long left;
        private boolean wrong;

        Fixed(Link link, long length) {
            super(link);
            left = length;
        }

        private void fail(String why) throws IOException {
            wrong = true;
            link.close();
            throw new IOException(why);
        }

        public synchronized void write(byte[] b, int off, int len) throws IOException {
            needOpen(b, off, len);
            if (len > left) fail("too many bytes written");
            left -= len;
            link.out.write(b, off, len);
        }

        public void flush() throws IOException {
            link.out.flush();
        }

        public synchronized void close() throws IOException {
            if (closed) return;
            closed = true;
            if (wrong) return;
            if (left > 0) fail("insufficient data written");
            link.out.flush();
        }

        /** Whether all of it was written. */
        void check() throws IOException {
            if (wrong || left > 0) throw new IOException("Incomplete output stream");
        }

        void finish() throws IOException {
            check();
            close();
        }
    }

    /** In pieces with their sizes. */
    static final class Chunked extends Sent {
        private final byte[] buffer;
        private int size;

        Chunked(Link link, int chunk) {
            super(link);
            int most = most(chunk);
            buffer = new byte[most > 0 ? most : most(4096)];
        }

        /** The size of a chunk has the line before and the end of the line after. */
        private static int most(int chunk) {
            int data = chunk - 5;
            while (data > 0 && data + Integer.toHexString(data).length() + 4 > chunk) data--;
            return data;
        }

        private void send() throws IOException {
            if (size == 0) return;
            link.out.write((Integer.toHexString(size) + "\r\n").getBytes(StandardCharsets.ISO_8859_1));
            link.out.write(buffer, 0, size);
            link.out.write('\r');
            link.out.write('\n');
            size = 0;
        }

        public synchronized void write(byte[] b, int off, int len) throws IOException {
            needOpen(b, off, len);
            while (len > 0) {
                int count = Math.min(len, buffer.length - size);
                System.arraycopy(b, off, buffer, size, count);
                size += count;
                off += count;
                len -= count;
                if (size == buffer.length) send();
            }
        }

        public synchronized void flush() throws IOException {
            if (closed) return;
            send();
            link.out.flush();
        }

        public synchronized void close() throws IOException {
            if (closed) return;
            send();
            closed = true;
            link.out.write("0\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
            link.out.flush();
        }

        void finish() throws IOException {
            close();
        }
    }
}
