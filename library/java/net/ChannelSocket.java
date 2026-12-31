package java.net;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.AlreadyBoundException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.IllegalBlockingModeException;
import java.nio.channels.NotYetBoundException;
import java.nio.channels.NotYetConnectedException;
import java.nio.channels.SocketChannel;
import java.nio.channels.UnresolvedAddressException;
import java.nio.channels.UnsupportedAddressTypeException;
import java.util.Objects;

/** The socket of a channel. Its messages are not those of another socket, as in Java. */
final class ChannelSocket extends Socket {
    private static final class In extends InputStream {
        private final SocketChannelImpl channel;

        In(SocketChannelImpl channel) {
            this.channel = channel;
        }

        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
        }

        public int read(byte[] b, int off, int len) throws IOException {
            Objects.checkFromIndexSize(off, len, b.length);
            if (len == 0) return 0;
            if (!channel.isBlocking()) throw new IllegalBlockingModeException();
            int count = channel.read(ByteBuffer.wrap(b, off, len), channel.connection.timeout);
            if (count == SocketCalls.LATE) throw new SocketTimeoutException("Read timed out");
            return count;
        }

        public int available() throws IOException {
            channel.needOpen();
            return channel.connection.available();
        }

        public void close() throws IOException {
            channel.close();
        }
    }

    private static final class Out extends OutputStream {
        private final SocketChannelImpl channel;

        Out(SocketChannelImpl channel) {
            this.channel = channel;
        }

        public void write(int b) throws IOException {
            write(new byte[] {(byte) b}, 0, 1);
        }

        public void write(byte[] b, int off, int len) throws IOException {
            Objects.checkFromIndexSize(off, len, b.length);
            if (len == 0) return;
            if (!channel.isBlocking()) throw new IllegalBlockingModeException();
            channel.needOpen();
            if (channel.connection.outputShut) throw new ClosedChannelException();
            channel.write(ByteBuffer.wrap(b, off, len));
        }

        public void close() throws IOException {
            channel.close();
        }
    }

    private final SocketChannelImpl channel;

    ChannelSocket(SocketChannelImpl channel) {
        super(channel.connection);
        this.channel = channel;
    }

    private static SocketException with(String text, Exception cause) {
        SocketException problem = new SocketException(text);
        problem.initCause(cause);
        return problem;
    }

    /** What a socket throws where a channel throws that. */
    static SocketException asSocket(RuntimeException problem) {
        if (problem instanceof AlreadyBoundException) return with("Already bound", problem);
        if (problem instanceof NotYetBoundException) return with("Socket is not bound yet", problem);
        if (problem instanceof NotYetConnectedException) return with("Socket is not connected", problem);
        if (problem instanceof UnresolvedAddressException) return with("Unresolved address", problem);
        if (problem instanceof UnsupportedAddressTypeException) return with("Unsupported address type", problem);
        throw problem;
    }

    private static void needOpen(Connection connection) throws SocketException {
        if (connection.closed) throw with("Socket is closed", new ClosedChannelException());
    }

    static void set(Connection connection, int option, int value) throws SocketException {
        needOpen(connection);
        connection.setOption(option, value);
    }

    static int get(Connection connection, int option) throws SocketException {
        needOpen(connection);
        return connection.option(option);
    }

    private void set(int option, int value) throws SocketException {
        set(channel.connection, option, value);
    }

    private int get(int option) throws SocketException {
        return get(channel.connection, option);
    }

    public void connect(SocketAddress endpoint, int timeout) throws IOException {
        if (endpoint == null) throw new IllegalArgumentException("connect: The address can't be null");
        if (timeout < 0) throw new IllegalArgumentException("connect: timeout can't be negative");
        InetSocketAddress to;
        try {
            to = channel.connection.place(endpoint);
        } catch (UnresolvedAddressException e) {
            throw new UnknownHostException();
        } catch (IllegalArgumentException e) {
            throw asSocket(e);
        }
        if (!channel.isBlocking()) throw new IllegalBlockingModeException();
        channel.connect(to, timeout);
    }

    public void bind(SocketAddress bindpoint) throws IOException {
        try {
            channel.bind(bindpoint);
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw asSocket(e);
        }
    }

    public InetAddress getInetAddress() {
        return isKnown() ? channel.other.getAddress() : null;
    }

    /** There is, or was, another side. */
    private boolean isKnown() {
        return channel.other != null && !channel.isConnectionPending();
    }

    public InetAddress getLocalAddress() {
        return channel.own == null || !channel.isOpen() ? InetSocketAddress.any() : channel.own.getAddress();
    }

    public int getPort() {
        return isKnown() ? channel.other.getPort() : 0;
    }

    public int getLocalPort() {
        return channel.own == null ? -1 : channel.own.getPort();
    }

    public SocketAddress getRemoteSocketAddress() {
        return isKnown() ? channel.other : null;
    }

    public SocketAddress getLocalSocketAddress() {
        return channel.own;
    }

    public SocketChannel getChannel() {
        return channel;
    }

    private void needConnected() throws SocketException {
        if (!channel.isOpen()) throw new SocketException("Socket is closed");
        if (!channel.isConnected()) throw new SocketException("Socket is not connected");
    }

    public InputStream getInputStream() throws IOException {
        needConnected();
        if (isInputShutdown()) throw new SocketException("Socket input is shutdown");
        return new In(channel);
    }

    public OutputStream getOutputStream() throws IOException {
        needConnected();
        if (isOutputShutdown()) throw new SocketException("Socket output is shutdown");
        return new Out(channel);
    }

    public void setTcpNoDelay(boolean on) throws SocketException {
        set(Connection.NO_DELAY, on ? 1 : 0);
    }

    public boolean getTcpNoDelay() throws SocketException {
        return get(Connection.NO_DELAY) != 0;
    }

    public void setSoLinger(boolean on, int linger) throws SocketException {
        set(Connection.LINGER, on ? Math.max(-1, Math.min(linger, 0xFFFF)) + 1 : 0);
    }

    public int getSoLinger() throws SocketException {
        return get(Connection.LINGER) - 1;
    }

    public void sendUrgentData(int data) throws IOException {
        if (!channel.isBlocking()) throw new IllegalBlockingModeException();
        channel.urgent(data);
    }

    public void setOOBInline(boolean on) throws SocketException {
        set(Connection.URGENT_INLINE, on ? 1 : 0);
    }

    public boolean getOOBInline() throws SocketException {
        return get(Connection.URGENT_INLINE) != 0;
    }

    public void setSoTimeout(int timeout) throws SocketException {
        if (isClosed()) throw new SocketException("Socket is closed");
        if (timeout < 0) throw new IllegalArgumentException("timeout < 0");
        channel.connection.timeout = timeout;
    }

    public void setSendBufferSize(int size) throws SocketException {
        if (size <= 0) throw new IllegalArgumentException("Invalid send size");
        set(Connection.SEND_SIZE, size);
    }

    public int getSendBufferSize() throws SocketException {
        return get(Connection.SEND_SIZE);
    }

    public void setReceiveBufferSize(int size) throws SocketException {
        if (size <= 0) throw new IllegalArgumentException("Invalid receive size");
        set(Connection.RECEIVE_SIZE, size);
    }

    public int getReceiveBufferSize() throws SocketException {
        return get(Connection.RECEIVE_SIZE);
    }

    public void setKeepAlive(boolean on) throws SocketException {
        set(Connection.KEEP_ALIVE, on ? 1 : 0);
    }

    public boolean getKeepAlive() throws SocketException {
        return get(Connection.KEEP_ALIVE) != 0;
    }

    public void setTrafficClass(int tc) throws SocketException {
        needOpen(channel.connection);
        if (tc < 0 || tc > 255) throw new IllegalArgumentException("Invalid IP_TOS value");
        set(Connection.TRAFFIC_CLASS, tc);
    }

    public int getTrafficClass() throws SocketException {
        return get(Connection.TRAFFIC_CLASS);
    }

    public void setReuseAddress(boolean on) throws SocketException {
        set(Connection.REUSE_ADDRESS, on ? 1 : 0);
    }

    public boolean getReuseAddress() throws SocketException {
        return get(Connection.REUSE_ADDRESS) != 0;
    }

    public void close() throws IOException {
        channel.close();
    }

    public void shutdownInput() throws IOException {
        try {
            channel.shutdownInput();
        } catch (NotYetConnectedException e) {
            throw asSocket(e);
        }
    }

    public void shutdownOutput() throws IOException {
        try {
            channel.shutdownOutput();
        } catch (NotYetConnectedException e) {
            throw asSocket(e);
        }
    }

    public String toString() {
        return isConnected() ? "Socket[addr=" + getInetAddress() + ",port=" + getPort() + ",localport=" + getLocalPort() + "]" : "Socket[unconnected]";
    }

    public boolean isConnected() {
        return channel.isConnected();
    }

    public boolean isBound() {
        return channel.own != null;
    }
}
