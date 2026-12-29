package java.net;

import java.io.IOException;
import java.util.Objects;
import java.util.Set;

/** What a socket and its streams share. So the streams do not lead back to the socket. */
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

    private static final int NONE = -1;
    private static final int GONE = -2;

    private final boolean server;
    /** The program closed it. If it only failed to connect, it is `GONE` and not closed. */
    boolean closed;
    boolean inputShut;
    boolean outputShut;
    int timeout;
    private int file = NONE;
    private boolean ended;
    private boolean reset;

    Connection(boolean server) {
        this.server = server;
    }

    private Connection(int file) {
        server = false;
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
        if (file == NONE) file = checked(SocketCalls.open(server));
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

    Connection accept() throws IOException {
        int result = SocketCalls.accept(file(), timeout);
        if (result == SocketCalls.LATE) throw new SocketTimeoutException("Accept timed out");
        return new Connection(checked(result));
    }

    /** The address on this side, or on the other one. */
    InetSocketAddress address(boolean other) throws IOException {
        byte[] found = new byte[25];
        found[0] = (byte) (other ? 1 : 0);
        checked(SocketCalls.address(file(), found));
        int size = found[0];
        byte[] bytes = new byte[size];
        System.arraycopy(found, 1, bytes, 0, size);
        int scope = number(found, size + 1);
        InetAddress address = size == 4 ? new Inet4Address(null, bytes) : new Inet6Address(null, bytes, scope == 0 ? -1 : scope, null);
        return new InetSocketAddress(address.isAnyLocalAddress() ? null : address, number(found, size + 5));
    }

    private static int number(byte[] bytes, int at) {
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
        needOpen();
        if (!names().contains(name)) throw new UnsupportedOperationException("'" + name + "' not supported");
        return switch (name.name()) {
            case "SO_KEEPALIVE" -> KEEP_ALIVE;
            case "SO_SNDBUF" -> SEND_SIZE;
            case "SO_RCVBUF" -> RECEIVE_SIZE;
            case "SO_REUSEADDR" -> REUSE_ADDRESS;
            case "SO_REUSEPORT" -> REUSE_PORT;
            case "SO_LINGER" -> LINGER;
            case "IP_TOS" -> TRAFFIC_CLASS;
            default -> NO_DELAY;
        };
    }

    /** Java also has the TCP_KEEP options of `jdk.net`. */
    Set<SocketOption<?>> names() {
        if (server) return Set.of(StandardSocketOptions.SO_RCVBUF, StandardSocketOptions.SO_REUSEADDR, StandardSocketOptions.SO_REUSEPORT, StandardSocketOptions.IP_TOS);
        return Set.of(StandardSocketOptions.SO_KEEPALIVE, StandardSocketOptions.SO_SNDBUF, StandardSocketOptions.SO_RCVBUF, StandardSocketOptions.SO_REUSEADDR, StandardSocketOptions.SO_REUSEPORT, StandardSocketOptions.SO_LINGER, StandardSocketOptions.IP_TOS, StandardSocketOptions.TCP_NODELAY);
    }

    @SuppressWarnings("unchecked")
    <T> T option(SocketOption<T> name) throws IOException {
        int option = optionOf(name);
        int value = option == LINGER ? linger() : option(option);
        return (T) (name.type() == Boolean.class ? (Object) (value != 0) : (Object) value);
    }

    <T> void setOption(SocketOption<T> name, T value) throws IOException {
        int option = optionOf(name);
        if (value == null) throw new IllegalArgumentException("Invalid value 'null'");
        if (value instanceof Boolean) {
            setOption(option, (Boolean) value ? 1 : 0);
            return;
        }
        int number = (Integer) value;
        if ((option == SEND_SIZE || option == RECEIVE_SIZE) && number < 0) throw new IllegalArgumentException("Invalid send/receive buffer size");
        if (option == TRAFFIC_CLASS && (number < 0 || number > 255)) throw new IllegalArgumentException("Invalid IP_TOS value");
        setOption(option, option == LINGER ? Math.max(-1, Math.min(number, 0xFFFF)) + 1 : number);
    }
}
