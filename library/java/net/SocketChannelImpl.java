package java.net;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.nio.channels.AlreadyBoundException;
import java.nio.channels.AlreadyConnectedException;
import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.ConnectionPendingException;
import java.nio.channels.NoConnectionPendingException;
import java.nio.channels.NotYetConnectedException;
import java.nio.channels.SelectionKey;
import java.nio.channels.SocketChannel;
import java.nio.channels.spi.SelectorProvider;
import java.util.Objects;
import java.util.Set;

final class SocketChannelImpl extends SocketChannel implements Selectable {
    final Connection connection;
    private final Object reading = new Object();
    private final Object writing = new Object();
    private volatile boolean pending;
    /** The addresses of the two sides, or null. */
    InetSocketAddress own;
    InetSocketAddress other;
    /** It holds this channel. */
    private WeakReference<Socket> socket;

    SocketChannelImpl(SelectorProvider provider, Connection connection) {
        super(provider);
        this.connection = connection;
    }

    /** Takes over what a server got. */
    SocketChannelImpl accepted() throws IOException {
        own = connection.address(false);
        other = connection.address(true);
        return this;
    }

    public int file() throws IOException {
        return connection.file();
    }

    public int ready(boolean input, boolean output) {
        if (pending) return output ? SelectionKey.OP_CONNECT : 0;
        return isConnected() ? (input ? SelectionKey.OP_READ : 0) | (output ? SelectionKey.OP_WRITE : 0) : 0;
    }

    void needOpen() throws ClosedChannelException {
        if (!isOpen()) throw new ClosedChannelException();
    }

    /** What Java says instead when it would wait. */
    private void needOpenToWait() throws ClosedChannelException {
        if (!isOpen()) throw isBlocking() ? new AsynchronousCloseException() : new ClosedChannelException();
    }

    private void needConnected() throws ClosedChannelException {
        needOpen();
        if (!isConnected()) throw new NotYetConnectedException();
    }

    public SocketChannel bind(SocketAddress local) throws IOException {
        synchronized (reading) {
            synchronized (writing) {
                needOpen();
                if (pending) throw new ConnectionPendingException();
                if (own != null) throw new AlreadyBoundException();
                connection.bind(local == null ? connection.anywhere() : connection.place(local));
                own = connection.address(false);
                return this;
            }
        }
    }

    public boolean connect(SocketAddress remote) throws IOException {
        return connect(connection.place(remote), 0);
    }

    /** If it waits, that many milliseconds at most. */
    boolean connect(InetSocketAddress to, int millis) throws IOException {
        InetAddress address = to.getAddress();
        if (address.isAnyLocalAddress()) address = InetAddress.getLocalHost();
        synchronized (reading) {
            synchronized (writing) {
                needOpenToWait();
                if (isConnected()) throw new AlreadyConnectedException();
                if (pending) throw new ConnectionPendingException();
                Connection.needQuiet(this);
                try {
                    boolean done = connection.begin(address, to.getPort());
                    own = connection.address(false);
                    if (!done) {
                        pending = true;
                        other = new InetSocketAddress(address, to.getPort());
                        if (!isBlocking()) return false;
                        if (!connection.await(this, true, millis)) throw new SocketTimeoutException("Connect timed out");
                        connection.finish();
                        pending = false;
                        own = connection.address(false);
                    }
                    other = new InetSocketAddress(address, to.getPort());
                    return true;
                } catch (IOException e) {
                    close();
                    throw e;
                }
            }
        }
    }

    public boolean finishConnect() throws IOException {
        synchronized (reading) {
            synchronized (writing) {
                needOpenToWait();
                if (isConnected()) return true;
                if (!pending) throw new NoConnectionPendingException();
                Connection.needQuiet(this);
                try {
                    if (isBlocking()) connection.await(this, true, 0);
                    if (!connection.finish()) return false;
                    pending = false;
                    own = connection.address(false);
                    return true;
                } catch (IOException e) {
                    close();
                    throw e;
                }
            }
        }
    }

    public boolean isConnected() {
        return other != null && !pending && isOpen();
    }

    public boolean isConnectionPending() {
        return pending && isOpen();
    }

    public SocketAddress getLocalAddress() throws IOException {
        needOpen();
        return own;
    }

    public SocketAddress getRemoteAddress() throws IOException {
        needOpen();
        return other;
    }

    public int read(ByteBuffer dst) throws IOException {
        Objects.requireNonNull(dst);
        int count = read(dst, 0);
        return count == SocketCalls.LATE ? 0 : count;
    }

    /** Returns `LATE` if there was not enough time. */
    int read(ByteBuffer dst, int millis) throws IOException {
        synchronized (reading) {
            needConnected();
            if (connection.inputShut) return -1;
            if (dst.isReadOnly()) throw new IllegalArgumentException("Read-only buffer");
            return connection.read(this, dst, null, millis);
        }
    }

    public long read(ByteBuffer[] dsts, int offset, int length) throws IOException {
        Objects.checkFromIndexSize(offset, length, dsts.length);
        synchronized (reading) {
            needConnected();
            if (connection.inputShut) return -1;
            long count = connection.read(this, dsts, offset, length);
            return count == SocketCalls.LATE ? 0 : count;
        }
    }

    private void needOutput() throws ClosedChannelException {
        needConnected();
        if (connection.outputShut) throw new AsynchronousCloseException();
    }

    public int write(ByteBuffer src) throws IOException {
        Objects.requireNonNull(src);
        synchronized (writing) {
            needOutput();
            return connection.write(this, src);
        }
    }

    public long write(ByteBuffer[] srcs, int offset, int length) throws IOException {
        Objects.checkFromIndexSize(offset, length, srcs.length);
        synchronized (writing) {
            needOutput();
            return connection.write(this, srcs, offset, length);
        }
    }

    void urgent(int data) throws IOException {
        synchronized (writing) {
            needOutput();
            connection.urgent(data);
        }
    }

    public SocketChannel shutdownInput() throws IOException {
        needConnected();
        if (!connection.inputShut) connection.shutdown(false);
        return this;
    }

    public SocketChannel shutdownOutput() throws IOException {
        needConnected();
        if (!connection.outputShut) connection.shutdown(true);
        return this;
    }

    public <T> SocketChannel setOption(SocketOption<T> name, T value) throws IOException {
        connection.setOption(name, value);
        return this;
    }

    public <T> T getOption(SocketOption<T> name) throws IOException {
        return connection.option(name);
    }

    public Set<SocketOption<?>> supportedOptions() {
        return connection.names();
    }

    public synchronized Socket socket() {
        Socket one = socket == null ? null : socket.get();
        if (one == null) {
            one = new ChannelSocket(this);
            socket = new WeakReference<>(one);
        }
        return one;
    }

    protected void implCloseSelectableChannel() {
        connection.close();
    }

    /** Nobody may be in the middle of something. */
    protected void implConfigureBlocking(boolean block) {
        synchronized (reading) {
            synchronized (writing) {
                return;
            }
        }
    }

    public String toString() {
        StringBuilder text = new StringBuilder("java.nio.channels.SocketChannel[");
        if (!isOpen()) return text.append("closed]").toString();
        text.append(isConnected() ? "connected" : pending ? "connection-pending" : "unconnected");
        if (connection.inputShut) text.append(" ishut");
        if (connection.outputShut) text.append(" oshut");
        if (own != null) text.append(" local=").append(own);
        if (other != null) text.append(" remote=").append(other);
        return text.append(']').toString();
    }
}
