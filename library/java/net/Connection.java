package java.net;

import java.io.IOException;
import java.nio.channels.ClosedChannelException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** What a socket and its streams share. So the streams do not lead back to the socket. One for datagrams is here too. */
final class Connection {
    static final int KEEP_ALIVE = 0;
    static final int SEND_SIZE = 1;
    static final int RECEIVE_SIZE = 2;
    static final int REUSE_ADDRESS = 3;
    static final int REUSE_PORT = 4;
    static final int LINGER = 5;
    static final int TRAFFIC_CLASS = 6;
    static final int NO_DELAY = 7;
    static final int URGENT_INLINE = 8;
    static final int BROADCAST = 9;
    static final int GROUP_HOPS = 10;
    static final int GROUP_LOOP = 11;
    static final int GROUP_INTERFACE = 12;
    static final int HOPS = 13;

    static final int CLIENT = 0;
    static final int SERVER = 1;
    static final int DATAGRAMS = 2;

    private static final int NONE = -1;
    private static final int GONE = -2;

    private final int kind;
    /** The program closed it. If it only failed to connect, it is `GONE` and not closed. */
    boolean closed;
    boolean inputShut;
    boolean outputShut;
    int timeout;
    private int file = NONE;
    private boolean ended;
    private boolean reset;
    private final List<Group> groups = new ArrayList<>(0);

    Connection(int kind) {
        this(kind, NONE);
    }

    private Connection(int kind, int file) {
        this.kind = kind;
        this.file = file;
    }

    private static SocketException problem(int error) {
        String text = SocketCalls.problem(error);
        return switch (error) {
            case 60, 61, 57 -> new ConnectException(text); // ETIMEDOUT, ECONNREFUSED, ENOTCONN
            case 65 -> new NoRouteToHostException(text); // EHOSTUNREACH
            case 1, 13, 48, 49 -> new BindException(text); // EPERM, EACCES, EADDRINUSE, EADDRNOTAVAIL
            default -> new SocketException(text);
        };
    }

    private static int checked(int result) throws SocketException {
        if (result >= 0) return result;
        throw result == SocketCalls.CLOSED ? new SocketException("Socket closed") : problem(-result);
    }

    private int file() throws SocketException {
        if (file == GONE) throw new SocketException("Socket closed");
        if (file == NONE) file = checked(SocketCalls.open(kind));
        return file;
    }

    void needOpen() throws SocketException {
        if (closed) throw new SocketException("Socket is closed");
    }

    void close() {
        closed = true;
        leave();
    }

    private void leave() {
        int old = file;
        file = GONE;
        if (old >= 0) SocketCalls.close(old);
    }

    void bind(InetSocketAddress to) throws IOException {
        InetAddress address = to.getAddress();
        checked(SocketCalls.bind(file(), address.getAddress(), address.scope(), to.getPort()));
    }

    void listen(int backlog) throws IOException {
        checked(SocketCalls.listen(file(), backlog));
    }

    void connect(InetAddress address, int port, int millis) throws IOException {
        int result = SocketCalls.connect(file(), address.getAddress(), address.scope(), port, millis);
        if (result >= 0) return;
        leave();
        if (result == SocketCalls.LATE) throw new SocketTimeoutException("Connect timed out");
        checked(result);
    }

    /** Whether anyone answers there, be it with a refusal. */
    boolean reaches(InetAddress address, int port, int millis) throws IOException {
        int result = SocketCalls.connect(file(), address.getAddress(), address.scope(), port, millis);
        return result >= 0 || result == -61; // ECONNREFUSED
    }

    Connection accept() throws IOException {
        int result = SocketCalls.accept(file(), timeout);
        if (result == SocketCalls.LATE) throw new SocketTimeoutException("Accept timed out");
        return new Connection(CLIENT, checked(result));
    }

    /** The address on this side, or on the other one. */
    InetSocketAddress address(boolean other) throws IOException {
        byte[] found = new byte[25];
        found[0] = (byte) (other ? 1 : 0);
        checked(SocketCalls.address(file(), found));
        InetSocketAddress place = place(found);
        return place.getAddress().isAnyLocalAddress() && kind != DATAGRAMS ? new InetSocketAddress(place.getPort()) : place;
    }

    private static InetSocketAddress place(byte[] found) {
        int size = found[0];
        byte[] bytes = new byte[size];
        System.arraycopy(found, 1, bytes, 0, size);
        int scope = number(found, size + 1);
        InetAddress address = size == 4 ? new Inet4Address(null, bytes) : new Inet6Address(null, bytes, scope == 0 ? -1 : scope, null);
        return new InetSocketAddress(address, number(found, size + 5));
    }

    static int number(byte[] bytes, int at) {
        int number = 0;
        for (int i = 0; i < 4; i++) number = number << 8 | bytes[at + i] & 0xFF;
        return number;
    }

    int read(byte[] b, int off, int len) throws IOException {
        Objects.checkFromIndexSize(off, len, b.length);
        if (len == 0) return 0;
        if (reset) throw new SocketException("Connection reset");
        if (ended) return -1;
        int result = inputShut && file != GONE ? 0 : SocketCalls.read(file(), b, off, len, timeout);
        if (result == SocketCalls.LATE) throw new SocketTimeoutException("Read timed out");
        if (result == -54) { // ECONNRESET
            reset = true;
            throw new SocketException("Connection reset");
        }
        ended = result == 0;
        return ended ? -1 : checked(result);
    }

    int available() throws IOException {
        int file = file();
        return inputShut ? 0 : checked(SocketCalls.available(file));
    }

    /** Two threads do not mix what they write. */
    void write(byte[] b, int off, int len) throws IOException {
        Objects.checkFromIndexSize(off, len, b.length);
        if (len == 0) return;
        synchronized (this) {
            checked(SocketCalls.write(file(), b, off, len));
        }
    }

    void urgent(int data) throws IOException {
        checked(SocketCalls.urgent(file(), data));
    }

    void send(byte[] b, int off, int len, InetAddress address, int port) throws IOException {
        int result = address == null ? SocketCalls.send(file(), b, off, len, null, 0, 0) : SocketCalls.send(file(), b, off, len, address.getAddress(), address.scope(), port);
        if (result == -61) throw new PortUnreachableException(); // ECONNREFUSED
        checked(result);
    }

    /** Waits for the next datagram, as long as `timeout` says. Returns how much of it there was room for, and where it is from. */
    int receive(byte[] b, int off, int len, InetSocketAddress[] from) throws IOException {
        byte[] found = new byte[25];
        int result = SocketCalls.receive(file(), b, off, len, found, timeout);
        if (result == SocketCalls.LATE) throw new SocketTimeoutException("Receive timed out");
        if (result == -61) throw new PortUnreachableException(); // ECONNREFUSED
        checked(result);
        from[0] = place(found);
        return result;
    }

    /** From here on it only gets what comes from there. What it has already is gone. */
    void connect(InetSocketAddress to) throws IOException {
        InetAddress address = to.getAddress();
        checked(SocketCalls.connect(file(), address.getAddress(), address.scope(), to.getPort(), 0));
        while (SocketCalls.receive(file(), new byte[0], 0, 0, new byte[25], SocketCalls.AT_ONCE) >= 0) continue;
    }

    /** Takes back what `connect` did. */
    void disconnect(InetSocketAddress own) throws IOException {
        InetAddress address = own.getAddress();
        if (checked(SocketCalls.disconnect(file(), address.getAddress(), address.scope(), own.getPort())) == 0) return;
        for (Group one : groups) checked(SocketCalls.group(file(), one.address.getAddress(), one.number, true));
    }

    private record Group(InetAddress address, int number) {}

    void group(InetAddress group, int number, boolean join) throws IOException {
        int result = SocketCalls.group(file(), group.getAddress(), number, join);
        if (result == -48) throw new SocketException("Already a member of group"); // EADDRINUSE
        if (result == -49 && !join) throw new SocketException("Not a member of group"); // EADDRNOTAVAIL
        checked(result);
        if (join) groups.add(new Group(group, number));
        else groups.remove(new Group(group, number));
    }

    void shutdown(boolean output) throws IOException {
        checked(SocketCalls.shutdown(file(), output));
        if (output) outputShut = true;
        else inputShut = true;
    }

    int option(int option) throws SocketException {
        return checked(SocketCalls.option(file(), option));
    }

    void setOption(int option, int value) throws SocketException {
        checked(SocketCalls.setOption(file(), option, value));
    }

    int linger() throws SocketException {
        return option(LINGER) - 1;
    }

    private int optionOf(SocketOption<?> name) throws SocketException {
        Objects.requireNonNull(name);
        if (kind != DATAGRAMS) needOpen();
        if (!names().contains(name)) throw new UnsupportedOperationException("'" + name + "' not supported");
        return switch (name.name()) {
            case "SO_KEEPALIVE" -> KEEP_ALIVE;
            case "SO_SNDBUF" -> SEND_SIZE;
            case "SO_RCVBUF" -> RECEIVE_SIZE;
            case "SO_REUSEADDR" -> REUSE_ADDRESS;
            case "SO_REUSEPORT" -> REUSE_PORT;
            case "SO_LINGER" -> LINGER;
            case "SO_BROADCAST" -> BROADCAST;
            case "IP_TOS" -> TRAFFIC_CLASS;
            case "IP_MULTICAST_TTL" -> GROUP_HOPS;
            case "IP_MULTICAST_LOOP" -> GROUP_LOOP;
            case "IP_MULTICAST_IF" -> GROUP_INTERFACE;
            default -> NO_DELAY;
        };
    }

    /** Java also has the TCP_KEEP options of `jdk.net`. */
    Set<SocketOption<?>> names() {
        return switch (kind) {
            case SERVER -> Set.of(StandardSocketOptions.SO_RCVBUF, StandardSocketOptions.SO_REUSEADDR, StandardSocketOptions.SO_REUSEPORT, StandardSocketOptions.IP_TOS);
            case DATAGRAMS -> Set.of(StandardSocketOptions.SO_SNDBUF, StandardSocketOptions.SO_RCVBUF, StandardSocketOptions.SO_REUSEADDR, StandardSocketOptions.SO_REUSEPORT, StandardSocketOptions.SO_BROADCAST, StandardSocketOptions.IP_TOS, StandardSocketOptions.IP_MULTICAST_IF, StandardSocketOptions.IP_MULTICAST_TTL, StandardSocketOptions.IP_MULTICAST_LOOP);
            default -> Set.of(StandardSocketOptions.SO_KEEPALIVE, StandardSocketOptions.SO_SNDBUF, StandardSocketOptions.SO_RCVBUF, StandardSocketOptions.SO_REUSEADDR, StandardSocketOptions.SO_REUSEPORT, StandardSocketOptions.SO_LINGER, StandardSocketOptions.IP_TOS, StandardSocketOptions.TCP_NODELAY);
        };
    }

    @SuppressWarnings("unchecked")
    <T> T option(SocketOption<T> name) throws IOException {
        int option = optionOf(name);
        if (closed) throw new ClosedChannelException();
        int value = option == LINGER ? linger() : option(option);
        if (option == GROUP_INTERFACE) return (T) (value == 0 ? null : NetworkInterface.getByIndex(value));
        return (T) (name.type() == Boolean.class ? (Object) (value != 0) : (Object) value);
    }

    <T> void setOption(SocketOption<T> name, T value) throws IOException {
        int option = optionOf(name);
        if (value == null || kind == DATAGRAMS && !name.type().isInstance(value)) throw new IllegalArgumentException("Invalid value '" + value + "'");
        if (closed) throw new ClosedChannelException();
        if (value instanceof Boolean) {
            setOption(option, (Boolean) value ? 1 : 0);
            return;
        }
        if (option == GROUP_INTERFACE) {
            setOption(option, ((NetworkInterface) value).getIndex());
            return;
        }
        int number = (Integer) value;
        if ((option == SEND_SIZE || option == RECEIVE_SIZE) && number < 0) throw new IllegalArgumentException("Invalid send/receive buffer size");
        if (option == TRAFFIC_CLASS && (number < 0 || number > 255)) throw new IllegalArgumentException("Invalid IP_TOS value");
        if (option == GROUP_HOPS && (number < 0 || number > 255)) throw new IllegalArgumentException("Invalid TTL/hop value");
        setOption(option, option == LINGER ? Math.max(-1, Math.min(number, 0xFFFF)) + 1 : number);
    }
}
