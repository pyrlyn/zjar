package java.net;

import java.io.Closeable;
import java.io.IOException;
import java.nio.channels.ServerSocketChannel;
import java.util.Set;

public class ServerSocket implements Closeable {
    private final Connection connection;
    private InetSocketAddress own;

    public ServerSocket() throws IOException {
        this(new Connection(Connection.SERVER));
    }

    /** For one of a channel, which has it. */
    ServerSocket(Connection connection) {
        this.connection = connection;
    }

    /** Only one of a channel has it. */
    public ServerSocketChannel getChannel() {
        return null;
    }

    public ServerSocket(int port) throws IOException {
        this(port, 50, null);
    }

    public ServerSocket(int port, int backlog) throws IOException {
        this(port, backlog, null);
    }

    public ServerSocket(int port, int backlog, InetAddress bindAddr) throws IOException {
        if (port < 0 || port > 0xFFFF) throw new IllegalArgumentException("Port value out of range: " + port);
        connection = new Connection(Connection.SERVER);
        try {
            bind(new InetSocketAddress(bindAddr, port), backlog);
        } catch (IOException e) {
            close();
            throw e;
        }
    }

    public void bind(SocketAddress endpoint) throws IOException {
        bind(endpoint, 50);
    }

    public void bind(SocketAddress endpoint, int backlog) throws IOException {
        connection.needOpen();
        if (own != null) throw new SocketException("Already bound");
        if (endpoint != null && !(endpoint instanceof InetSocketAddress)) throw new IllegalArgumentException("Unsupported address type");
        InetSocketAddress to = endpoint == null ? new InetSocketAddress(0) : (InetSocketAddress) endpoint;
        if (to.isUnresolved()) throw new SocketException("Unresolved address");
        connection.bind(to);
        connection.listen(backlog < 1 ? 50 : backlog);
        own = new InetSocketAddress(to.getAddress(), connection.address(false).getPort());
    }

    public InetAddress getInetAddress() {
        return own == null ? null : own.getAddress();
    }

    public int getLocalPort() {
        return own == null ? -1 : own.getPort();
    }

    public SocketAddress getLocalSocketAddress() {
        return own;
    }

    public Socket accept() throws IOException {
        connection.needOpen();
        if (own == null) throw new SocketException("Socket is not bound yet");
        Socket socket = new Socket();
        implAccept(socket);
        return socket;
    }

    protected final void implAccept(Socket s) throws IOException {
        Connection one = connection.accept();
        try {
            s.accepted(one);
        } catch (IOException e) {
            one.close();
            throw e;
        }
    }

    public void close() throws IOException {
        connection.close();
    }

    public boolean isBound() {
        return own != null;
    }

    public boolean isClosed() {
        return connection.closed;
    }

    public synchronized void setSoTimeout(int timeout) throws SocketException {
        connection.needOpen();
        if (timeout < 0) throw new IllegalArgumentException("timeout < 0");
        connection.timeout = timeout;
    }

    public synchronized int getSoTimeout() throws IOException {
        connection.needOpen();
        return connection.timeout;
    }

    public void setReuseAddress(boolean on) throws SocketException {
        connection.needOpen();
        connection.setOption(Connection.REUSE_ADDRESS, on ? 1 : 0);
    }

    public boolean getReuseAddress() throws SocketException {
        connection.needOpen();
        return connection.option(Connection.REUSE_ADDRESS) != 0;
    }

    public String toString() {
        return own == null ? "ServerSocket[unbound]" : "ServerSocket[addr=" + getInetAddress() + ",localport=" + getLocalPort() + "]";
    }

    public synchronized void setReceiveBufferSize(int size) throws SocketException {
        if (size <= 0) throw new IllegalArgumentException("negative receive size");
        connection.needOpen();
        connection.setOption(Connection.RECEIVE_SIZE, size);
    }

    public synchronized int getReceiveBufferSize() throws SocketException {
        connection.needOpen();
        return connection.option(Connection.RECEIVE_SIZE);
    }

    public void setPerformancePreferences(int connectionTime, int latency, int bandwidth) {}

    public <T> ServerSocket setOption(SocketOption<T> name, T value) throws IOException {
        connection.setOption(name, value);
        return this;
    }

    public <T> T getOption(SocketOption<T> name) throws IOException {
        return connection.option(name);
    }

    public Set<SocketOption<?>> supportedOptions() {
        return connection.names();
    }
}
