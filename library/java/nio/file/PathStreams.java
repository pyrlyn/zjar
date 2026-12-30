package java.nio.file;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.ClosedChannelException;
import java.util.Objects;

/** The streams that Files gives. In Java they are those of a channel. */
final class PathStreams {
    private PathStreams() {}

    static final class In extends InputStream {
        private int file;

        In(int file) {
            this.file = file;
        }

        private int open() throws IOException {
            if (file < 0) throw new ClosedChannelException();
            return file;
        }

        private static long done(long result) throws IOException {
            if (result < 0) throw new IOException(PathCalls.problem((int) -result));
            return result;
        }

        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
        }

        public int read(byte[] b, int off, int len) throws IOException {
            Objects.checkFromIndexSize(off, len, b.length);
            if (len == 0) return 0;
            int count = (int) done(PathCalls.read(open(), b, off, len));
            return count == 0 ? -1 : count;
        }

        private long rest() throws IOException {
            return done(PathCalls.size(open())) - done(PathCalls.move(file, 0));
        }

        public int available() throws IOException {
            return (int) Math.min(Integer.MAX_VALUE, Math.max(0, rest()));
        }

        /** Also back, but not over an end. */
        public long skip(long n) throws IOException {
            long rest = rest(), at = done(PathCalls.move(file, 0));
            long by = n > 0 ? Math.min(n, Math.max(rest, 0)) : Math.max(n, -at);
            return done(PathCalls.move(file, by)) - at;
        }

        public void close() throws IOException {
            if (file < 0) return;
            int old = file;
            file = -1;
            done(PathCalls.close(old));
        }
    }

    static final class Out extends OutputStream {
        private int file;

        Out(int file) {
            this.file = file;
        }

        public void write(int b) throws IOException {
            write(new byte[] {(byte) b}, 0, 1);
        }

        public void write(byte[] b, int off, int len) throws IOException {
            if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
            if (len == 0) return;
            if (file < 0) throw new ClosedChannelException();
            In.done(PathCalls.write(file, b, off, len));
        }

        public void close() throws IOException {
            if (file < 0) return;
            int old = file;
            file = -1;
            In.done(PathCalls.close(old));
        }
    }
}
