package java.net;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.Pipe;
import java.nio.channels.SelectableChannel;
import java.nio.channels.SelectionKey;
import java.nio.channels.spi.SelectorProvider;
import java.util.Objects;

final class PipeImpl extends Pipe {
    /** Java says something else when it would wait. */
    private static ClosedChannelException closed(SelectableChannel channel) {
        return channel.isBlocking() ? new AsynchronousCloseException() : new ClosedChannelException();
    }

    private static final class Source extends SourceChannel implements Selectable {
        private final Connection connection;
        private final Object reading = new Object();

        Source(SelectorProvider provider, Connection connection) {
            super(provider);
            this.connection = connection;
        }

        public int file() throws IOException {
            return connection.file();
        }

        public int ready(boolean input, boolean output) {
            return input ? SelectionKey.OP_READ : 0;
        }

        public int read(ByteBuffer dst) throws IOException {
            Objects.requireNonNull(dst);
            synchronized (reading) {
                if (!isOpen()) throw closed(this);
                if (dst.isReadOnly()) throw new IllegalArgumentException("Read-only buffer");
                int count = connection.read(this, dst, null, 0);
                return count == SocketCalls.LATE ? 0 : count;
            }
        }

        public long read(ByteBuffer[] dsts, int offset, int length) throws IOException {
            Objects.checkFromIndexSize(offset, length, dsts.length);
            synchronized (reading) {
                if (!isOpen()) throw closed(this);
                long count = connection.read(this, dsts, offset, length);
                return count == SocketCalls.LATE ? 0 : count;
            }
        }

        public long read(ByteBuffer[] dsts) throws IOException {
            return read(dsts, 0, dsts.length);
        }

        protected void implCloseSelectableChannel() {
            connection.close();
        }

        protected void implConfigureBlocking(boolean block) {
            synchronized (reading) {
                return;
            }
        }
    }

    private static final class Sink extends SinkChannel implements Selectable {
        private final Connection connection;
        private final Object writing = new Object();

        Sink(SelectorProvider provider, Connection connection) {
            super(provider);
            this.connection = connection;
        }

        public int file() throws IOException {
            return connection.file();
        }

        public int ready(boolean input, boolean output) {
            return output ? SelectionKey.OP_WRITE : 0;
        }

        public int write(ByteBuffer src) throws IOException {
            Objects.requireNonNull(src);
            synchronized (writing) {
                if (!isOpen()) throw closed(this);
                return connection.write(this, src);
            }
        }

        public long write(ByteBuffer[] srcs, int offset, int length) throws IOException {
            Objects.checkFromIndexSize(offset, length, srcs.length);
            synchronized (writing) {
                if (!isOpen()) throw closed(this);
                return connection.write(this, srcs, offset, length);
            }
        }

        public long write(ByteBuffer[] srcs) throws IOException {
            return write(srcs, 0, srcs.length);
        }

        protected void implCloseSelectableChannel() {
            connection.close();
        }

        protected void implConfigureBlocking(boolean block) {
            synchronized (writing) {
                return;
            }
        }
    }

    private final Source source;
    private final Sink sink;

    PipeImpl(SelectorProvider provider) throws IOException {
        Connection[] ends = Connection.pipe();
        source = new Source(provider, ends[0]);
        sink = new Sink(provider, ends[1]);
    }

    public SourceChannel source() {
        return source;
    }

    public SinkChannel sink() {
        return sink;
    }
}
