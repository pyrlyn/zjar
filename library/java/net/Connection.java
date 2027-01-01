package java.net;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.ClosedByInterruptException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.channels.UnsupportedAddressTypeException;
import java.nio.channels.spi.AbstractSelectableChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** What a socket and its streams share. So the streams do not lead back to the socket. One for datagrams, and that of a channel or an end of a pipe, is here too. */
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
    static final int PIPE = 3;

    /** As many bytes as buffers that are taken together have at most. */
    private static final int TOGETHER = 1 << 20;

    private static final int NONE = -1;
    private static final int GONE = -2;

    private final int kind;
    /** Whether it is that of a channel, which has other options and addresses. */
    private boolean ofChannel;
    /** Whether it is for IPv4 only. */
    private boolean four;
    /** The program closed it. If it only failed to connect, it is `GONE` and not closed. */
    boolean closed;
    boolean inputShut;
    boolean outputShut;
    int timeout;
    private int file = NONE;
    private boolean ended;
    private boolean connected;
    private boolean reset;
    private final List<Group> groups = new ArrayList<>(0);

    Connection(int kind) {
        this(kind, NONE);
    }

    private Connection(int kind, int file) {
        this.kind = kind;
        this.file = file;
    }

    /** With a file for what is there already, or `NONE`. */
    static Connection ofChannel(int kind, int file, boolean four) throws IOException {
        Connection one = new Connection(kind, file);
        one.ofChannel = true;
        one.four = four;
        one.file();
        return one;
    }

    /** Two, for a pipe. */
    static Connection[] pipe() throws IOException {
        int[] ends = new int[2];
        checked(SocketCalls.pipe(ends));
        return new Connection[] {ofChannel(PIPE, ends[0], false), ofChannel(PIPE, ends[1], false)};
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

    static int checked(int result) throws SocketException {
        if (result >= 0) return result;
        throw result == SocketCalls.CLOSED ? new SocketException("Socket closed") : problem(-result);
    }

    int file() throws SocketException {
        if (file == GONE) throw new SocketException("Socket closed");
        if (file == NONE) file = checked(SocketCalls.open(kind, four));
        return file;
    }

    void needOpen() throws SocketException {
        if (closed) throw new SocketException("Socket is closed");
    }

    void close() {
        closed = true;
        leave();
    }

    /** Nothing goes over it from here on. */
    void leave() {
        int old = file;
        file = GONE;
        if (old >= 0) SocketCalls.close(old);
    }

    void bind(InetSocketAddress to) throws IOException {
        checked(SocketCalls.bind(file(), to.getAddress().getAddress(), to.getAddress().scope(), to.getPort()));
    }

    /** What a channel can use as an address. */
    InetSocketAddress place(SocketAddress address) {
        Objects.requireNonNull(address);
        if (!(address instanceof InetSocketAddress place)) throw new UnsupportedAddressTypeException();
        if (place.isUnresolved()) throw new UnresolvedAddressException();
        if (four && place.getAddress() instanceof Inet6Address) throw new UnsupportedAddressTypeException();
        return place;
    }

    /** Where a channel is bound without an address. */
    InetSocketAddress anywhere() {
        return new InetSocketAddress(four ? InetSocketAddress.any() : new Inet6Address(null, new byte[16], -1, null), 0);
    }

    /** What interrupts do to a channel that waits. */
    static void needQuiet(AbstractSelectableChannel channel) throws IOException {
        if (!channel.isBlocking() || !Thread.currentThread().isInterrupted()) return;
        channel.close();
        throw new ClosedByInterruptException();
    }

    /** Waits for something to read, or room to write. Says whether there was time enough. */
    boolean await(AbstractSelectableChannel channel, boolean output, int millis) throws IOException {
        int result = SocketCalls.await(file(), output, millis);
        if (result == SocketCalls.CLOSED) throw new AsynchronousCloseException();
        needQuiet(channel);
        if (result != SocketCalls.LATE) checked(result);
        return result != SocketCalls.LATE;
    }

    /** Begins to connect. Returns whether that is all. */
    boolean begin(InetAddress address, int port) throws IOException {
        int result = SocketCalls.connect(file(), address.getAddress(), address.scope(), port, SocketCalls.AT_ONCE);
        if (result != SocketCalls.LATE) checked(result);
        return result != SocketCalls.LATE;
    }

    boolean finish() throws IOException {
        int result = SocketCalls.finish(file());
        if (result != SocketCalls.LATE) checked(result);
        return result != SocketCalls.LATE;
    }

    /** Null if there is none. */
    Connection acceptNow() throws IOException {
        int result = SocketCalls.accept(file(), SocketCalls.AT_ONCE);
        return result == SocketCalls.LATE ? null : ofChannel(CLIENT, checked(result), four);
    }

    private int counted(int result) throws IOException {
        if (result >= 0) return result;
        if (result == -61 && kind == DATAGRAMS) throw new PortUnreachableException(); // ECONNREFUSED
        reset |= result == -54 && kind == CLIENT; // ECONNRESET
        if (reset) throw new SocketException("Connection reset");
        throw new IOException(SocketCalls.problem(-result));
    }

    /** Sends one datagram for a channel, or none if there is no room and it does not wait. */
    int send(AbstractSelectableChannel channel, ByteBuffer from, InetSocketAddress to) throws IOException {
        needQuiet(channel);
        int length = from.remaining();
        boolean direct = from.hasArray();
        byte[] bytes = direct ? from.array() : new byte[length];
        if (!direct) from.duplicate().get(bytes);
        int at = direct ? from.arrayOffset() + from.position() : 0;
        InetAddress address = to.getAddress();
        while (true) {
            int count = SocketCalls.send(file(), bytes, at, length, address.getAddress(), address.scope(), to.getPort(), SocketCalls.AT_ONCE);
            if (count == SocketCalls.LATE) {
                if (!channel.isBlocking()) return 0;
                await(channel, true, 0);
                continue;
            }
            if (count == -61) counted(count);
            checked(count);
            from.position(from.position() + length);
            return length;
        }
    }

    /** Reads for a channel. Returns -1 at the end, and `LATE` if there was not enough time. Without `from` it takes no datagram that it has no room for. */
    int read(AbstractSelectableChannel channel, ByteBuffer to, InetSocketAddress[] from, int millis) throws IOException {
        needQuiet(channel);
        if (reset) counted(-54);
        int length = to.remaining();
        if (length == 0 && from == null) return 0;
        boolean direct = to.hasArray();
        byte[] bytes = direct ? to.array() : new byte[kind == DATAGRAMS ? Math.min(length, 0xFFFF) : length];
        int at = direct ? to.arrayOffset() + to.position() : 0;
        byte[] found = kind == DATAGRAMS ? new byte[25] : null;
        while (true) {
            int count = kind == DATAGRAMS ? SocketCalls.receive(file(), bytes, at, direct ? length : bytes.length, found, SocketCalls.AT_ONCE) : SocketCalls.read(file(), bytes, at, length, SocketCalls.AT_ONCE);
            if (count == SocketCalls.LATE) {
                if (!channel.isBlocking() || !await(channel, false, millis)) return SocketCalls.LATE;
                continue;
            }
            if (counted(count) == 0 && kind != DATAGRAMS) return -1;
            if (direct) to.position(to.position() + count);
            else to.put(bytes, 0, count);
            if (from != null) from[0] = place(found);
            return count;
        }
    }

    long read(AbstractSelectableChannel channel, ByteBuffer[] to, int offset, int length) throws IOException {
        long room = 0;
        for (int i = offset; i < offset + length; i++) {
            if (to[i].isReadOnly()) throw new IllegalArgumentException("Read-only buffer");
            room += to[i].remaining();
        }
        ByteBuffer all = ByteBuffer.allocate((int) Math.min(room, TOGETHER));
        int count = read(channel, all, null, 0);
        all.flip();
        for (int i = offset; i < offset + length && all.hasRemaining(); i++) {
            all.limit(all.position() + Math.min(to[i].remaining(), count - all.position()));
            to[i].put(all);
            all.limit(count);
        }
        return count;
    }

    /** All of it if the channel waits. */
    int write(AbstractSelectableChannel channel, ByteBuffer from) throws IOException {
        needQuiet(channel);
        int length = from.remaining();
        boolean direct = from.hasArray();
        byte[] bytes = direct ? from.array() : new byte[length];
        if (!direct) from.duplicate().get(bytes);
        int at = direct ? from.arrayOffset() + from.position() : 0;
        int start = from.position();
        int done = 0;
        while (done < length) {
            int count = SocketCalls.put(file(), bytes, at + done, length - done);
            if (count == SocketCalls.LATE) {
                if (!channel.isBlocking()) break;
                await(channel, true, 0);
                continue;
            }
            if (count < 0 && kind != DATAGRAMS) throw new IOException(SocketCalls.problem(-count));
            done += counted(count);
            from.position(start + done);
        }
        return done;
    }

    long write(AbstractSelectableChannel channel, ByteBuffer[] from, int offset, int length) throws IOException {
        long rest = 0;
        for (int i = offset; i < offset + length; i++) rest += from[i].remaining();
        long done = 0;
        do {
            ByteBuffer all = ByteBuffer.allocate((int) Math.min(rest, TOGETHER));
            for (int i = offset; i < offset + length && all.hasRemaining(); i++) {
                ByteBuffer one = from[i].duplicate();
                one.limit(one.position() + Math.min(one.remaining(), all.remaining()));
                all.put(one);
            }
            all.flip();
            int count = write(channel, all);
            int left = count;
            for (int i = offset; i < offset + length && left > 0; i++) {
                int taken = Math.min(from[i].remaining(), left);
                from[i].position(from[i].position() + taken);
                left -= taken;
            }
            done += count;
            rest -= count;
            if (all.hasRemaining()) break;
        } while (rest > 0);
        return done;
    }

    void listen(int backlog) throws IOException {
        checked(SocketCalls.listen(file(), backlog));
    }

    void connect(InetAddress address, int port, int millis) throws IOException {
        int file = file();
        if (connected) throw new SocketException("Already connected");
        int result = SocketCalls.connect(file, address.getAddress(), address.scope(), port, millis);
        connected = result >= 0;
        if (connected) return;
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
        return place.getAddress().isAnyLocalAddress() && kind != DATAGRAMS && !ofChannel ? new InetSocketAddress(place.getPort()) : place;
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
        return read(b, off, len, timeout);
    }

    int read(byte[] b, int off, int len, int timeout) throws IOException {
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
        int result = address == null ? SocketCalls.send(file(), b, off, len, null, 0, 0, 0) : SocketCalls.send(file(), b, off, len, address.getAddress(), address.scope(), port, 0);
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

    /** For datagrams: the address on this side and that it is connected to, or null. */
    InetSocketAddress own;
    InetSocketAddress remote;

    /** That of the system, which `connect` can change. */
    InetSocketAddress current() {
        try {
            return own == null ? null : address(false);
        } catch (IOException e) {
            return own;
        }
    }

    /** Takes back what `connect` did. */
    synchronized void disconnect() throws IOException {
        if (closed || remote == null) return;
        remote = null;
        InetAddress address = own.getAddress();
        if (checked(SocketCalls.disconnect(file(), address.getAddress(), address.scope(), own.getPort())) == 0) return;
        for (Group one : groups) checked(SocketCalls.group(file(), one.address.getAddress(), one.from(), one.number, true));
    }

    private record Group(InetAddress address, InetAddress source, int number) {
        byte[] from() {
            return source == null ? null : source.getAddress();
        }
    }

    /** With a source, or null for whatever is sent to the group. */
    void group(InetAddress address, InetAddress source, int number, boolean join) throws IOException {
        Group group = new Group(address, source, number);
        int result = SocketCalls.group(file(), address.getAddress(), group.from(), number, join);
        if (result == -48) throw new SocketException("Already a member of group"); // EADDRINUSE
        if (result == -49 && !join) throw new SocketException("Not a member of group"); // EADDRNOTAVAIL
        checked(result);
        if (join) groups.add(group);
        else groups.remove(group);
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
        if (kind != DATAGRAMS && !ofChannel) needOpen();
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
            case SERVER -> ofChannel ? Set.of(StandardSocketOptions.SO_RCVBUF, StandardSocketOptions.SO_REUSEADDR, StandardSocketOptions.SO_REUSEPORT) : Set.of(StandardSocketOptions.SO_RCVBUF, StandardSocketOptions.SO_REUSEADDR, StandardSocketOptions.SO_REUSEPORT, StandardSocketOptions.IP_TOS);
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
