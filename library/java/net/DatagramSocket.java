package java.net;

import java.io.Closeable;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.AlreadyBoundException;
import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.DatagramChannel;
import java.nio.channels.IllegalBlockingModeException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.channels.UnsupportedAddressTypeException;
import java.util.Objects;
import java.util.Set;

public class DatagramSocket implements Closeable {
    private final Connection connection;
    /** That it is the socket of, or null. */
    private final DatagramChannelImpl channel;
    /** The address that `setInterface` got, and the interface that is for. */
    private InetAddress chosen;
    private NetworkInterface chosenFor;

    public DatagramSocket() throws SocketException {
        this(new InetSocketAddress(0));
    }

    public DatagramSocket(SocketAddress bindaddr) throws SocketException {
        this(bindaddr, false);
    }

    DatagramSocket(DatagramChannelImpl channel) {
        connection = channel.connection;
        this.channel = channel;
    }

    DatagramSocket(SocketAddress bindaddr, boolean shared) throws SocketException {
        connection = new Connection(Connection.DATAGRAMS);
        channel = null;
        connection.setOption(Connection.BROADCAST, 1);
        if (shared) connection.setOption(Connection.REUSE_ADDRESS, 1);
        if (bindaddr == null) return;
        try {
            bind(bindaddr);
        } finally {
            if (connection.own == null) connection.close();
        }
    }

    public DatagramSocket(int port) throws SocketException {
        this(port, null);
    }

    public DatagramSocket(int port, InetAddress laddr) throws SocketException {
        this(new InetSocketAddress(laddr, port));
    }

    private static SocketException with(SocketException problem, Exception cause) {
        problem.initCause(cause);
        return problem;
    }

    private Connection open() throws SocketException {
        if (connection.closed) throw with(new SocketException("Socket is closed"), new ClosedChannelException());
        return connection;
    }

    /** For what the system says with an exception of its own, or of one that is closed. */
    private static SocketException asSocket(IOException problem) {
        if (problem instanceof SocketException known) return known;
        return with(new SocketException(problem.getMessage()), problem);
    }

    private static InetSocketAddress checked(SocketAddress address) throws SocketException {
        if (!(address instanceof InetSocketAddress place)) throw new UnsupportedAddressTypeException();
        if (place.isUnresolved()) throw with(new SocketException("Unresolved address"), new UnresolvedAddressException());
        return place;
    }

    public void bind(SocketAddress addr) throws SocketException {
        InetSocketAddress place = addr == null ? new InetSocketAddress(0) : checked(addr);
        synchronized (connection) {
            open();
            if (connection.own != null) throw with(new SocketException("Already bound"), new AlreadyBoundException());
            try {
                connection.bind(place);
                connection.own = connection.address(false);
            } catch (IOException e) {
                throw asSocket(e);
            }
        }
    }

    /** The first use gives it a port. */
    private void needBound() throws SocketException {
        synchronized (connection) {
            if (connection.own == null) bind(null);
        }
    }

    private void connectTo(InetSocketAddress to) throws SocketException {
        synchronized (connection) {
            if (connection.closed) return;
            if (to.getPort() == 0) throw new SocketException("Can't connect to port 0");
            needBound();
            try {
                connection.connect(to);
            } catch (IOException e) {
                throw asSocket(e);
            }
            connection.remote = to;
        }
    }

    public void connect(InetAddress address, int port) {
        if (address == null) throw new IllegalArgumentException("Address can't be null");
        try {
            connectTo(new InetSocketAddress(address, port));
        } catch (SocketException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void connect(SocketAddress addr) throws SocketException {
        if (addr == null) throw new IllegalArgumentException("Address can't be null");
        connectTo(checked(addr));
    }

    public void disconnect() {
        try {
            connection.disconnect();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Only one of a channel has it. */
    public DatagramChannel getChannel() {
        return channel;
    }

    public boolean isBound() {
        return connection.own != null;
    }

    public boolean isConnected() {
        return connection.remote != null;
    }

    public InetAddress getInetAddress() {
        return connection.remote == null ? null : connection.remote.getAddress();
    }

    public int getPort() {
        return connection.remote == null ? -1 : connection.remote.getPort();
    }

    public SocketAddress getRemoteSocketAddress() {
        return connection.remote;
    }

    public SocketAddress getLocalSocketAddress() {
        return isClosed() || !isBound() ? null : new InetSocketAddress(getLocalAddress(), getLocalPort());
    }

    public void send(DatagramPacket p) throws IOException {
        synchronized (p) {
            InetAddress address = p.getAddress();
            int port = p.getPort();
            InetSocketAddress to = connection.remote;
            if (to == null) {
                if (address == null) throw new IllegalArgumentException("Address not set");
                if (port == 0) throw new SocketException("Can't send to port 0");
            } else if (address == null) {
                p.setSocketAddress(to);
            } else if (!address.equals(to.getAddress()) || port != to.getPort()) {
                throw new IllegalArgumentException("Connected and packet address differ");
            }
            if (connection.closed) throw with(new SocketException("Socket closed"), new ClosedChannelException());
            if (channel != null && !channel.isBlocking()) throw new IllegalBlockingModeException();
            needBound();
            try {
                connection.send(p.getData(), p.getOffset(), p.getLength(), to == null ? address : null, port);
            } catch (SocketException e) {
                throw connection.closed ? with(e, new AsynchronousCloseException()) : e;
            }
        }
    }

    public void receive(DatagramPacket p) throws IOException {
        synchronized (p) {
            if (connection.closed) throw with(new SocketException("Socket closed"), new ClosedChannelException());
            if (channel != null && !channel.isBlocking()) throw new IllegalBlockingModeException();
            needBound();
            InetSocketAddress[] from = new InetSocketAddress[1];
            try {
                if (channel != null && !connection.await(channel, false, connection.timeout)) throw new SocketTimeoutException("Receive timed out");
                int count = connection.receive(p.getData(), p.getOffset(), p.room(), from);
                p.received(count, from[0]);
            } catch (ClosedChannelException e) {
                throw with(new SocketException("Socket closed"), e);
            } catch (SocketException e) {
                throw connection.closed ? with(e, new AsynchronousCloseException()) : e;
            }
        }
    }

    /** What it is without an address. */
    private static InetAddress none() {
        return new Inet4Address("0.0.0.0", new byte[4]);
    }

    public InetAddress getLocalAddress() {
        if (isClosed()) return null;
        return isBound() ? connection.current().getAddress() : none();
    }

    public int getLocalPort() {
        if (isClosed()) return -1;
        return isBound() ? connection.current().getPort() : 0;
    }

    public void setSoTimeout(int timeout) throws SocketException {
        connection.needOpen();
        if (timeout < 0) throw new IllegalArgumentException("timeout < 0");
        connection.timeout = timeout;
    }

    public int getSoTimeout() throws SocketException {
        connection.needOpen();
        return connection.timeout;
    }

    public void setSendBufferSize(int size) throws SocketException {
        if (size <= 0) throw new IllegalArgumentException("Invalid send size");
        open().setOption(Connection.SEND_SIZE, size);
    }

    public int getSendBufferSize() throws SocketException {
        return open().option(Connection.SEND_SIZE);
    }

    public void setReceiveBufferSize(int size) throws SocketException {
        if (size <= 0) throw new IllegalArgumentException("Invalid receive size");
        open().setOption(Connection.RECEIVE_SIZE, size);
    }

    public int getReceiveBufferSize() throws SocketException {
        return open().option(Connection.RECEIVE_SIZE);
    }

    public void setReuseAddress(boolean on) throws SocketException {
        open().setOption(Connection.REUSE_ADDRESS, on ? 1 : 0);
    }

    public boolean getReuseAddress() throws SocketException {
        return open().option(Connection.REUSE_ADDRESS) != 0;
    }

    public void setBroadcast(boolean on) throws SocketException {
        open().setOption(Connection.BROADCAST, on ? 1 : 0);
    }

    public boolean getBroadcast() throws SocketException {
        return open().option(Connection.BROADCAST) != 0;
    }

    public void setTrafficClass(int tc) throws SocketException {
        open();
        if (tc < 0 || tc > 255) throw new IllegalArgumentException("Invalid IP_TOS value");
        connection.setOption(Connection.TRAFFIC_CLASS, tc);
    }

    public int getTrafficClass() throws SocketException {
        return open().option(Connection.TRAFFIC_CLASS);
    }

    public void close() {
        if (connection.closed) return;
        if (channel == null) {
            connection.close();
            return;
        }
        try {
            channel.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public boolean isClosed() {
        return connection.closed;
    }

    public <T> DatagramSocket setOption(SocketOption<T> name, T value) throws IOException {
        connection.setOption(name, value);
        return this;
    }

    public <T> T getOption(SocketOption<T> name) throws IOException {
        return connection.option(name);
    }

    public Set<SocketOption<?>> supportedOptions() {
        return connection.names();
    }

    private void group(SocketAddress address, NetworkInterface on, boolean join) throws IOException {
        if (!(address instanceof InetSocketAddress place)) throw new IllegalArgumentException("Unsupported address type");
        InetAddress group = place.getAddress();
        if (group == null) throw new SocketException("Unresolved address");
        if (!group.isMulticastAddress()) throw new SocketException("Not a multicast address");
        connection.needOpen();
        connection.group(group, null, on != null ? on.getIndex() : connection.option(Connection.GROUP_INTERFACE), join);
    }

    public void joinGroup(SocketAddress mcastaddr, NetworkInterface netIf) throws IOException {
        group(mcastaddr, netIf, true);
    }

    public void leaveGroup(SocketAddress mcastaddr, NetworkInterface netIf) throws IOException {
        group(mcastaddr, netIf, false);
    }

    /** With the interface that is set, or else the one that the system finds. */
    void group(InetAddress group, boolean join) throws IOException {
        open();
        group(new InetSocketAddress(Objects.requireNonNull(group), 0), null, join);
    }

    int groupHops() throws IOException {
        return open().option(Connection.GROUP_HOPS);
    }

    void setGroupHops(int hops) throws IOException {
        open();
        connection.setOption(StandardSocketOptions.IP_MULTICAST_TTL, hops);
    }

    boolean groupLoop() throws SocketException {
        return open().option(Connection.GROUP_LOOP) != 0;
    }

    void setGroupLoop(boolean on) throws SocketException {
        open().setOption(Connection.GROUP_LOOP, on ? 1 : 0);
    }

    NetworkInterface groupInterface() throws SocketException {
        int number = open().option(Connection.GROUP_INTERFACE);
        NetworkInterface found = number == 0 ? null : NetworkInterface.getByIndex(number);
        return found != null ? found : new NetworkInterface(none());
    }

    void setGroupInterface(NetworkInterface to) throws SocketException {
        open();
        try {
            connection.setOption(StandardSocketOptions.IP_MULTICAST_IF, to);
        } catch (IOException e) {
            throw asSocket(e);
        }
    }

    InetAddress groupAddress() throws SocketException {
        NetworkInterface now = groupInterface();
        if (now.equals(chosenFor)) return chosen;
        return now.getInetAddresses().hasMoreElements() ? now.getInetAddresses().nextElement() : none();
    }

    void setGroupAddress(InetAddress address) throws SocketException {
        if (address == null) throw new SocketException("Invalid value 'null'");
        NetworkInterface on = NetworkInterface.getByInetAddress(address);
        if (on == null) throw new SocketException("No network interface with address " + address.getHostAddress());
        setGroupInterface(on);
        chosen = address;
        chosenFor = on;
    }
}
