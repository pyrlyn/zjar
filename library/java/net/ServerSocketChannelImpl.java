package java.net;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.channels.AlreadyBoundException;
import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.NotYetBoundException;
import java.nio.channels.SelectionKey;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.channels.spi.SelectorProvider;
import java.util.Set;

final class ServerSocketChannelImpl extends ServerSocketChannel implements Selectable {
    final Connection connection;
    private final Object accepting = new Object();
    InetSocketAddress own;
    /** It holds this channel. */
    private WeakReference<ServerSocket> socket;

    ServerSocketChannelImpl(SelectorProvider provider, boolean four) throws IOException {
        super(provider);
        connection = Connection.ofChannel(Connection.SERVER, -1, four);
    }

    public int file() throws IOException {
        return connection.file();
    }

    public int ready(boolean input, boolean output) {
        return input ? SelectionKey.OP_ACCEPT : 0;
    }

    private void needOpen() throws ClosedChannelException {
        if (!isOpen()) throw new ClosedChannelException();
    }

    public synchronized ServerSocketChannel bind(SocketAddress local, int backlog) throws IOException {
        needOpen();
        if (own != null) throw new AlreadyBoundException();
        connection.bind(local == null ? connection.anywhere() : connection.place(local));
        connection.listen(backlog < 1 ? 50 : backlog);
        own = connection.address(false);
        return this;
    }

    public SocketChannel accept() throws IOException {
        return accept(0);
    }

    /** If it waits, that many milliseconds at most. */
    SocketChannel accept(int millis) throws IOException {
        synchronized (accepting) {
            // What Java says when it would wait.
            if (!isOpen()) throw isBlocking() ? new AsynchronousCloseException() : new ClosedChannelException();
            if (own == null) throw new NotYetBoundException();
            Connection.needQuiet(this);
            while (true) {
                Connection one = connection.acceptNow();
                if (one != null) return new SocketChannelImpl(provider(), one).accepted();
                if (!isBlocking()) return null;
                if (!connection.await(this, false, millis)) throw new SocketTimeoutException("Accept timed out");
            }
        }
    }

    public SocketAddress getLocalAddress() throws IOException {
        needOpen();
        return own;
    }

    public <T> ServerSocketChannel setOption(SocketOption<T> name, T value) throws IOException {
        connection.setOption(name, value);
        return this;
    }

    public <T> T getOption(SocketOption<T> name) throws IOException {
        return connection.option(name);
    }

    public Set<SocketOption<?>> supportedOptions() {
        return connection.names();
    }

    public synchronized ServerSocket socket() {
        ServerSocket one = socket == null ? null : socket.get();
        if (one == null) {
            one = new ChannelServerSocket(this);
            socket = new WeakReference<>(one);
        }
        return one;
    }

    protected void implCloseSelectableChannel() {
        connection.close();
    }

    protected void implConfigureBlocking(boolean block) {
        synchronized (accepting) {
            return;
        }
    }

    public String toString() {
        return "sun.nio.ch.ServerSocketChannelImpl[" + (!isOpen() ? "closed" : own == null ? "unbound" : own.toString()) + "]";
    }
}
