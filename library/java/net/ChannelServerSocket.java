package java.net;

import java.io.IOException;
import java.nio.channels.IllegalBlockingModeException;
import java.nio.channels.NotYetBoundException;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;

/** The socket of a channel. Its messages are not those of another socket, as in Java. */
final class ChannelServerSocket extends ServerSocket {
    private final ServerSocketChannelImpl channel;

    ChannelServerSocket(ServerSocketChannelImpl channel) {
        super(channel.connection);
        this.channel = channel;
    }

    public void bind(SocketAddress endpoint, int backlog) throws IOException {
        try {
            channel.bind(endpoint, backlog);
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw ChannelSocket.asSocket(e);
        }
    }

    public InetAddress getInetAddress() {
        return channel.own == null ? null : channel.own.getAddress();
    }

    public int getLocalPort() {
        return channel.own == null ? -1 : channel.own.getPort();
    }

    public SocketAddress getLocalSocketAddress() {
        return channel.own;
    }

    public Socket accept() throws IOException {
        int millis = channel.connection.timeout;
        if (millis > 0 && !channel.isBlocking()) throw new IllegalBlockingModeException();
        try {
            SocketChannel one = channel.accept(millis);
            if (one == null) throw new IllegalBlockingModeException();
            return one.socket();
        } catch (NotYetBoundException e) {
            throw ChannelSocket.asSocket(e);
        }
    }

    public void close() throws IOException {
        channel.close();
    }

    public ServerSocketChannel getChannel() {
        return channel;
    }

    public boolean isBound() {
        return channel.own != null;
    }

    public void setReuseAddress(boolean on) throws SocketException {
        ChannelSocket.set(channel.connection, Connection.REUSE_ADDRESS, on ? 1 : 0);
    }

    public boolean getReuseAddress() throws SocketException {
        return ChannelSocket.get(channel.connection, Connection.REUSE_ADDRESS) != 0;
    }

    public String toString() {
        return isBound() ? "ServerSocket[addr=" + getInetAddress() + ",localport=" + getLocalPort() + "]" : "ServerSocket[unbound]";
    }

    public void setReceiveBufferSize(int size) throws SocketException {
        if (size <= 0) throw new IllegalArgumentException("size cannot be 0 or negative");
        ChannelSocket.set(channel.connection, Connection.RECEIVE_SIZE, size);
    }

    public int getReceiveBufferSize() throws SocketException {
        return ChannelSocket.get(channel.connection, Connection.RECEIVE_SIZE);
    }
}
