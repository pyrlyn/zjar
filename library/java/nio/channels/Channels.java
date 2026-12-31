package java.nio.channels;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.ByteBuffer;
import java.nio.channels.spi.AbstractInterruptibleChannel;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.util.Objects;

/** Without what takes an AsynchronousByteChannel. */
public final class Channels {
    private static final int SOME = 8192;

    private Channels() {}

    public static InputStream newInputStream(ReadableByteChannel ch) {
        Objects.requireNonNull(ch, "ch");
        return new In(ch);
    }

    public static OutputStream newOutputStream(WritableByteChannel ch) {
        Objects.requireNonNull(ch, "ch");
        return new Out(ch);
    }

    public static ReadableByteChannel newChannel(InputStream in) {
        Objects.requireNonNull(in, "in");
        if (in.getClass() == FileInputStream.class) return ((FileInputStream) in).getChannel();
        return new OfIn(in);
    }

    public static WritableByteChannel newChannel(OutputStream out) {
        Objects.requireNonNull(out, "out");
        if (out.getClass() == FileOutputStream.class) return ((FileOutputStream) out).getChannel();
        return new OfOut(out);
    }

    public static Reader newReader(ReadableByteChannel ch, CharsetDecoder dec, int minBufferCap) {
        Objects.requireNonNull(ch, "ch");
        return new InputStreamReader(new In(ch), dec.reset());
    }

    public static Reader newReader(ReadableByteChannel ch, String csName) {
        Objects.requireNonNull(csName, "csName");
        return newReader(ch, Charset.forName(csName).newDecoder(), -1);
    }

    public static Reader newReader(ReadableByteChannel ch, Charset charset) {
        Objects.requireNonNull(charset, "charset");
        return newReader(ch, charset.newDecoder(), -1);
    }

    public static Writer newWriter(WritableByteChannel ch, CharsetEncoder enc, int minBufferCap) {
        Objects.requireNonNull(ch, "ch");
        return new OutputStreamWriter(new Out(ch), enc.reset());
    }

    public static Writer newWriter(WritableByteChannel ch, String csName) {
        Objects.requireNonNull(csName, "csName");
        return newWriter(ch, Charset.forName(csName).newEncoder(), -1);
    }

    public static Writer newWriter(WritableByteChannel ch, Charset charset) {
        Objects.requireNonNull(charset, "charset");
        return newWriter(ch, charset.newEncoder(), -1);
    }

    private static final class In extends InputStream {
        private final ReadableByteChannel ch;

        In(ReadableByteChannel ch) {
            this.ch = ch;
        }

        public synchronized int read() throws IOException {
            byte[] one = new byte[1];
            return read(one) == 1 ? one[0] & 0xFF : -1;
        }

        public synchronized int read(byte[] b, int off, int len) throws IOException {
            Objects.checkFromIndexSize(off, len, b.length);
            if (len == 0) return 0;
            if (!(ch instanceof SelectableChannel)) return ch.read(ByteBuffer.wrap(b, off, len));
            SelectableChannel its = (SelectableChannel) ch;
            synchronized (its.blockingLock()) {
                if (!its.isBlocking()) throw new IllegalBlockingModeException();
                return ch.read(ByteBuffer.wrap(b, off, len));
            }
        }

        public int available() throws IOException {
            if (!(ch instanceof SeekableByteChannel)) return 0;
            SeekableByteChannel its = (SeekableByteChannel) ch;
            return (int) Math.min(Integer.MAX_VALUE, Math.max(0, its.size() - its.position()));
        }

        public synchronized long skip(long n) throws IOException {
            if (!(ch instanceof SeekableByteChannel)) return super.skip(n);
            SeekableByteChannel its = (SeekableByteChannel) ch;
            long at = its.position();
            long to = n > 0 ? Math.max(at, Math.min(its.size(), at + n < 0 ? Long.MAX_VALUE : at + n)) : Math.max(at + n, 0);
            its.position(to);
            return to - at;
        }

        public void close() throws IOException {
            ch.close();
        }
    }

    private static final class Out extends OutputStream {
        private final WritableByteChannel ch;

        Out(WritableByteChannel ch) {
            this.ch = ch;
        }

        public synchronized void write(int b) throws IOException {
            write(new byte[] {(byte) b});
        }

        public synchronized void write(byte[] b, int off, int len) throws IOException {
            if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
            if (len == 0) return;
            if (!(ch instanceof SelectableChannel)) {
                writeAll(ByteBuffer.wrap(b, off, len));
                return;
            }
            SelectableChannel its = (SelectableChannel) ch;
            synchronized (its.blockingLock()) {
                if (!its.isBlocking()) throw new IllegalBlockingModeException();
                writeAll(ByteBuffer.wrap(b, off, len));
            }
        }

        private void writeAll(ByteBuffer all) throws IOException {
            while (all.hasRemaining()) {
                if (ch.write(all) <= 0) throw new RuntimeException("no bytes written");
            }
        }

        public void close() throws IOException {
            ch.close();
        }
    }

    private static final class OfIn extends AbstractInterruptibleChannel implements ReadableByteChannel {
        private final InputStream in;

        OfIn(InputStream in) {
            this.in = in;
        }

        public synchronized int read(ByteBuffer dst) throws IOException {
            if (!isOpen()) throw new ClosedChannelException();
            int length = dst.remaining();
            int total = 0;
            byte[] some = new byte[Math.min(length, SOME)];
            while (total < length) {
                if (total > 0 && in.available() <= 0) break;
                int count = in.read(some, 0, Math.min(length - total, SOME));
                if (count < 0) return total == 0 ? -1 : total;
                total += count;
                dst.put(some, 0, count);
            }
            return total;
        }

        protected void implCloseChannel() throws IOException {
            in.close();
        }
    }

    private static final class OfOut extends AbstractInterruptibleChannel implements WritableByteChannel {
        private final OutputStream out;

        OfOut(OutputStream out) {
            this.out = out;
        }

        public synchronized int write(ByteBuffer src) throws IOException {
            if (!isOpen()) throw new ClosedChannelException();
            int length = src.remaining();
            byte[] some = new byte[Math.min(length, SOME)];
            for (int total = 0; total < length; ) {
                int count = Math.min(length - total, SOME);
                src.get(some, 0, count);
                out.write(some, 0, count);
                total += count;
            }
            return length;
        }

        protected void implCloseChannel() throws IOException {
            out.close();
        }
    }
}
