package java.net;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.SocketChannel;
import java.util.Set;

public class Socket implements Closeable {
    private static final class SocketInputStream extends InputStream {
        private final Connection connection;

        SocketInputStream(Connection connection) {
            this.connection = connection;
        }

        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
        }

        public int read(byte[] b, int off, int len) throws IOException {
            return connection.read(b, off, len);
        }

        public int available() throws IOException {
            return connection.available();
        }

        public void close() throws IOException {
            connection.close();
        }
    }

    private static final class SocketOutputStream extends OutputStream {
        private final Connection connection;

        SocketOutputStream(Connection connection) {
            this.connection = connection;
        }

        public void write(int b) throws IOException {
            write(new byte[] {(byte) b}, 0, 1);
        }

        public void write(byte[] b, int off, int len) throws IOException {
            connection.write(b, off, len);
        }

        public void close() throws IOException {
            connection.close();
        }
    }

    Connection connection;
    private final Way way;
    /** Of the other side, once there is one. */
    InetSocketAddress other;
    /** Of this side, once it has one. */
    private InetSocketAddress own;
    private InputStream in;
    private OutputStream out;

    public Socket() {
        this(new Connection(Connection.CLIENT), new Socks(null));
    }

    private Socket(Connection connection, Way way) {
        this.connection = connection;
        this.way = way;
    }

    /** For one of a channel, which has it. */
    Socket(Connection connection) {
        this(connection, Way.DIRECT);
    }

    /** Only one of a channel has it. */
    public SocketChannel getChannel() {
        return null;
    }

    public Socket(Proxy proxy) {
        this(new Connection(Connection.CLIENT), way(proxy));
    }

    private static Way way(Proxy proxy) {
        if (proxy == null) throw new IllegalArgumentException("Invalid Proxy");
        return switch (proxy.type()) {
            case DIRECT -> Way.DIRECT;
            case HTTP -> new Tunnel(proxy);
            case SOCKS -> new Socks(proxy);
        };
    }

    public Socket(String host, int port) throws UnknownHostException, IOException {
        this(place(host, port), null);
    }

    public Socket(InetAddress address, int port) throws IOException {
        this(place(address, port), null);
    }

    public Socket(String host, int port, InetAddress localAddr, int localPort) throws IOException {
        this(place(host, port), new InetSocketAddress(localAddr, localPort));
    }

    public Socket(InetAddress address, int port, InetAddress localAddr, int localPort) throws IOException {
        this(place(address, port), new InetSocketAddress(localAddr, localPort));
    }

    private Socket(InetSocketAddress to, InetSocketAddress from) throws IOException {
        this();
        try {
            if (from != null) bind(from);
            connect(to);
        } catch (IOException | IllegalArgumentException e) {
            connection.close();
            throw e;
        }
    }

    private static InetSocketAddress place(String host, int port) throws UnknownHostException {
        return host != null ? new InetSocketAddress(host, port) : new InetSocketAddress(InetAddress.getByName(null), port);
    }

    private static InetSocketAddress place(InetAddress address, int port) {
        if (address == null) throw new NullPointerException();
        return new InetSocketAddress(address, port);
    }

    /** Takes over what a server got. */
    void accepted(Connection connection) throws IOException {
        other = connection.address(true);
        own = connection.address(false);
        this.connection = connection;
    }

    public void connect(SocketAddress endpoint) throws IOException {
        connect(endpoint, 0);
    }

    public void connect(SocketAddress endpoint, int timeout) throws IOException {
        if (endpoint == null) throw new IllegalArgumentException("connect: The address can't be null");
        if (timeout < 0) throw new IllegalArgumentException("connect: timeout can't be negative");
        connection.needOpen();
        if (other != null) throw new SocketException("already connected");
        if (!(endpoint instanceof InetSocketAddress)) throw new IllegalArgumentException("Unsupported address type");
        InetSocketAddress to = (InetSocketAddress) endpoint;
        InetSocketAddress there = way.connect(this, to, timeout);
        own = connection.address(false);
        other = there;
    }

    public void bind(SocketAddress bindpoint) throws IOException {
        connection.needOpen();
        if (own != null) throw new SocketException("Already bound");
        if (bindpoint != null && !(bindpoint instanceof InetSocketAddress)) throw new IllegalArgumentException("Unsupported address type");
        InetSocketAddress to = bindpoint == null ? new InetSocketAddress(0) : (InetSocketAddress) bindpoint;
        if (to.isUnresolved()) throw new SocketException("Unresolved address");
        connection.bind(to);
        own = connection.address(false);
    }

    public InetAddress getInetAddress() {
        return other == null ? null : other.getAddress();
    }

    public InetAddress getLocalAddress() {
        return own == null || connection.closed ? InetSocketAddress.any() : own.getAddress();
    }

    public int getPort() {
        return other == null ? 0 : other.getPort();
    }

    public int getLocalPort() {
        return own == null ? -1 : own.getPort();
    }

    public SocketAddress getRemoteSocketAddress() {
        return other == null || !other.isUnresolved() ? other : new InetSocketAddress(other.getPort());
    }

    public SocketAddress getLocalSocketAddress() {
        return own == null ? null : new InetSocketAddress(getLocalAddress(), getLocalPort());
    }

    private void needConnected() throws SocketException {
        connection.needOpen();
        if (other == null) throw new SocketException("Socket is not connected");
    }

    public InputStream getInputStream() throws IOException {
        needConnected();
        if (connection.inputShut) throw new SocketException("Socket input is shutdown");
        if (in == null) in = new SocketInputStream(connection);
        return in;
    }

    public OutputStream getOutputStream() throws IOException {
        needConnected();
        if (connection.outputShut) throw new SocketException("Socket output is shutdown");
        if (out == null) out = new SocketOutputStream(connection);
        return out;
    }

    private void set(int option, int value) throws SocketException {
        connection.needOpen();
        connection.setOption(option, value);
        if (other == null) way.option(option, value);
    }

    private int get(int option) throws SocketException {
        connection.needOpen();
        return connection.option(option);
    }

    public void setTcpNoDelay(boolean on) throws SocketException {
        set(Connection.NO_DELAY, on ? 1 : 0);
    }

    public boolean getTcpNoDelay() throws SocketException {
        return get(Connection.NO_DELAY) != 0;
    }

    public void setSoLinger(boolean on, int linger) throws SocketException {
        connection.needOpen();
        if (on && linger < 0) throw new IllegalArgumentException("invalid value for SO_LINGER");
        set(Connection.LINGER, on ? Math.min(linger, 0xFFFF) + 1 : 0);
    }

    public int getSoLinger() throws SocketException {
        return get(Connection.LINGER) - 1;
    }

    public void sendUrgentData(int data) throws IOException {
        if (other == null) throw new SocketException("Not connected");
        connection.urgent(data);
    }

    public void setOOBInline(boolean on) throws SocketException {
        set(Connection.URGENT_INLINE, on ? 1 : 0);
    }

    public boolean getOOBInline() throws SocketException {
        return get(Connection.URGENT_INLINE) != 0;
    }

    public synchronized void setSoTimeout(int timeout) throws SocketException {
        connection.needOpen();
        if (timeout < 0) throw new IllegalArgumentException("timeout can't be negative");
        connection.timeout = timeout;
    }

    public synchronized int getSoTimeout() throws SocketException {
        connection.needOpen();
        return connection.timeout;
    }

    public synchronized void setSendBufferSize(int size) throws SocketException {
        if (size <= 0) throw new IllegalArgumentException("negative send size");
        set(Connection.SEND_SIZE, size);
    }

    public synchronized int getSendBufferSize() throws SocketException {
        return get(Connection.SEND_SIZE);
    }

    public synchronized void setReceiveBufferSize(int size) throws SocketException {
        if (size <= 0) throw new IllegalArgumentException("invalid receive size");
        set(Connection.RECEIVE_SIZE, size);
    }

    public synchronized int getReceiveBufferSize() throws SocketException {
        return get(Connection.RECEIVE_SIZE);
    }

    public void setKeepAlive(boolean on) throws SocketException {
        set(Connection.KEEP_ALIVE, on ? 1 : 0);
    }

    public boolean getKeepAlive() throws SocketException {
        return get(Connection.KEEP_ALIVE) != 0;
    }

    public void setTrafficClass(int tc) throws SocketException {
        if (tc < 0 || tc > 255) throw new IllegalArgumentException("tc is not in range 0 -- 255");
        set(Connection.TRAFFIC_CLASS, tc);
    }

    public int getTrafficClass() throws SocketException {
        return connection.option(Connection.TRAFFIC_CLASS);
    }

    public void setReuseAddress(boolean on) throws SocketException {
        set(Connection.REUSE_ADDRESS, on ? 1 : 0);
    }

    public boolean getReuseAddress() throws SocketException {
        return get(Connection.REUSE_ADDRESS) != 0;
    }

    public void close() throws IOException {
        connection.close();
    }

    public void shutdownInput() throws IOException {
        needConnected();
        if (connection.inputShut) throw new SocketException("Socket input is already shutdown");
        connection.shutdown(false);
    }

    public void shutdownOutput() throws IOException {
        needConnected();
        if (connection.outputShut) throw new SocketException("Socket output is already shutdown");
        connection.shutdown(true);
    }

    public String toString() {
        return other == null ? "Socket[unconnected]" : "Socket[addr=" + getInetAddress() + ",port=" + getPort() + ",localport=" + getLocalPort() + "]";
    }

    public boolean isConnected() {
        return other != null;
    }

    public boolean isBound() {
        return own != null;
    }

    public boolean isClosed() {
        return connection.closed;
    }

    public boolean isInputShutdown() {
        return connection.inputShut;
    }

    public boolean isOutputShutdown() {
        return connection.outputShut;
    }

    public void setPerformancePreferences(int connectionTime, int latency, int bandwidth) {}

    public <T> Socket setOption(SocketOption<T> name, T value) throws IOException {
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
