package java.net;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.nio.channels.AlreadyBoundException;
import java.nio.channels.AlreadyConnectedException;
import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.DatagramChannel;
import java.nio.channels.MembershipKey;
import java.nio.channels.MulticastChannel;
import java.nio.channels.NotYetConnectedException;
import java.nio.channels.SelectionKey;
import java.nio.channels.spi.SelectorProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

final class DatagramChannelImpl extends DatagramChannel implements Selectable {
    /** One group that it is in. The keys for it hold the channel. */
    private static final class Membership {
        private final InetAddress group;
        private final NetworkInterface on;
        /** Whom it is for alone, or null. */
        private final InetAddress source;
        private boolean over;
        private WeakReference<Key> key;

        Membership(InetAddress group, NetworkInterface on, InetAddress source) {
            this.group = group;
            this.on = on;
            this.source = source;
        }
    }

    /** The system has no way to block a sender. */
    private static final class Key extends MembershipKey {
        private final DatagramChannelImpl channel;
        private final Membership membership;

        Key(DatagramChannelImpl channel, Membership membership) {
            this.channel = channel;
            this.membership = membership;
        }

        public boolean isValid() {
            return !membership.over;
        }

        public void drop() {
            channel.drop(membership);
        }

        public MembershipKey block(InetAddress source) throws IOException {
            if (!isValid()) throw new IllegalStateException("key is no longer valid");
            if (membership.source != null) throw new IllegalStateException("key is source-specific");
            checkSource(source, membership.group);
            throw new UnsupportedOperationException();
        }

        public MembershipKey unblock(InetAddress source) {
            throw new IllegalStateException("not blocked");
        }

        public MulticastChannel channel() {
            return channel;
        }

        public InetAddress group() {
            return membership.group;
        }

        public NetworkInterface networkInterface() {
            return membership.on;
        }

        public InetAddress sourceAddress() {
            return membership.source;
        }

        public String toString() {
            return "<" + membership.group.getHostAddress() + "," + membership.on.getName() + (membership.source == null ? "" : "," + membership.source.getHostAddress()) + ">";
        }
    }

    final Connection connection;
    private final boolean four;
    private final Object reading = new Object();
    private final Object writing = new Object();
    private final List<Membership> memberships = new ArrayList<>(0);
    /** It holds this channel. */
    private WeakReference<DatagramSocket> socket;

    DatagramChannelImpl(SelectorProvider provider, boolean four) throws IOException {
        super(provider);
        this.four = four;
        connection = Connection.ofChannel(Connection.DATAGRAMS, -1, four);
    }

    public int file() throws IOException {
        return connection.file();
    }

    public int ready(boolean input, boolean output) {
        return (input ? SelectionKey.OP_READ : 0) | (output ? SelectionKey.OP_WRITE : 0);
    }

    private void needOpen() throws ClosedChannelException {
        if (!isOpen()) throw new ClosedChannelException();
    }

    /** What Java says instead when it would wait. */
    private void needOpenToWait() throws ClosedChannelException {
        if (!isOpen()) throw isBlocking() ? new AsynchronousCloseException() : new ClosedChannelException();
    }

    public DatagramChannel bind(SocketAddress local) throws IOException {
        synchronized (connection) {
            needOpen();
            if (connection.own != null) throw new AlreadyBoundException();
            connection.bind(local == null ? connection.anywhere() : connection.place(local));
            connection.own = connection.address(false);
            return this;
        }
    }

    /** The first use gives it a port. */
    private void needBound() throws IOException {
        synchronized (connection) {
            if (connection.own == null) bind(null);
        }
    }

    public boolean isConnected() {
        return connection.remote != null;
    }

    public DatagramChannel connect(SocketAddress remote) throws IOException {
        InetSocketAddress to = connection.place(remote);
        synchronized (connection) {
            needOpen();
            if (isConnected()) throw new AlreadyConnectedException();
            if (to.getPort() == 0) throw new SocketException("Can't connect to port 0");
            needBound();
            connection.connect(to);
            connection.remote = to;
            return this;
        }
    }

    public DatagramChannel disconnect() throws IOException {
        connection.disconnect();
        return this;
    }

    public SocketAddress getLocalAddress() throws IOException {
        needOpen();
        return connection.current();
    }

    public SocketAddress getRemoteAddress() throws IOException {
        needOpen();
        return connection.remote;
    }

    public SocketAddress receive(ByteBuffer dst) throws IOException {
        if (dst.isReadOnly()) throw new IllegalArgumentException("Read-only buffer");
        synchronized (reading) {
            needOpenToWait();
            needBound();
            InetSocketAddress[] from = new InetSocketAddress[1];
            connection.read(this, dst, from, 0);
            return from[0];
        }
    }

    public int send(ByteBuffer src, SocketAddress target) throws IOException {
        Objects.requireNonNull(src);
        InetSocketAddress to = connection.place(target);
        synchronized (writing) {
            needOpenToWait();
            InetSocketAddress remote = connection.remote;
            if (remote != null) {
                if (!to.equals(remote)) throw new AlreadyConnectedException();
                return connection.write(this, src);
            }
            if (to.getPort() == 0) throw new SocketException("Can't send to port 0");
            needBound();
            return connection.send(this, src, to);
        }
    }

    private void needConnected() throws ClosedChannelException {
        needOpenToWait();
        if (!isConnected()) throw new NotYetConnectedException();
    }

    public int read(ByteBuffer dst) throws IOException {
        Objects.requireNonNull(dst);
        synchronized (reading) {
            needConnected();
            if (dst.isReadOnly()) throw new IllegalArgumentException("Read-only buffer");
            int count = connection.read(this, dst, null, 0);
            return count == SocketCalls.LATE ? 0 : count;
        }
    }

    public long read(ByteBuffer[] dsts, int offset, int length) throws IOException {
        Objects.checkFromIndexSize(offset, length, dsts.length);
        synchronized (reading) {
            needConnected();
            long count = connection.read(this, dsts, offset, length);
            return count == SocketCalls.LATE ? 0 : count;
        }
    }

    public int write(ByteBuffer src) throws IOException {
        Objects.requireNonNull(src);
        synchronized (writing) {
            needConnected();
            return connection.write(this, src);
        }
    }

    public long write(ByteBuffer[] srcs, int offset, int length) throws IOException {
        Objects.checkFromIndexSize(offset, length, srcs.length);
        synchronized (writing) {
            needConnected();
            return connection.write(this, srcs, offset, length);
        }
    }

    public <T> DatagramChannel setOption(SocketOption<T> name, T value) throws IOException {
        connection.setOption(name, value);
        return this;
    }

    public <T> T getOption(SocketOption<T> name) throws IOException {
        return connection.option(name);
    }

    public Set<SocketOption<?>> supportedOptions() {
        return connection.names();
    }

    public synchronized DatagramSocket socket() {
        DatagramSocket one = socket == null ? null : socket.get();
        if (one == null) {
            one = new DatagramSocket(this);
            socket = new WeakReference<>(one);
        }
        return one;
    }

    private static void checkSource(InetAddress source, InetAddress group) {
        if (source.isAnyLocalAddress()) throw new IllegalArgumentException("Source address is a wildcard address");
        if (source.isMulticastAddress()) throw new IllegalArgumentException("Source address is multicast address");
        if (source instanceof Inet4Address != group instanceof Inet4Address) throw new IllegalArgumentException("Source address is different type to group");
    }

    public MembershipKey join(InetAddress group, NetworkInterface interf) throws IOException {
        return register(group, interf, null);
    }

    public MembershipKey join(InetAddress group, NetworkInterface interf, InetAddress source) throws IOException {
        Objects.requireNonNull(source);
        checkSource(source, group);
        return register(group, interf, source);
    }

    private MembershipKey register(InetAddress group, NetworkInterface on, InetAddress source) throws IOException {
        if (!group.isMulticastAddress()) throw new IllegalArgumentException("Group not a multicast address");
        if (four && group instanceof Inet6Address) throw new IllegalArgumentException("Only IPv6 sockets can join IPv6 multicast group");
        Objects.requireNonNull(on);
        synchronized (memberships) {
            needOpen();
            Membership found = null;
            for (Membership one : memberships) {
                if (!one.group.equals(group) || !one.on.equals(on)) continue;
                if (source == null && one.source != null) throw new IllegalStateException("Already a member to receive all packets");
                if (source != null && one.source == null) throw new IllegalStateException("Already have source-specific membership");
                if (Objects.equals(one.source, source)) found = one;
            }
            if (source != null && !four) throw new UnsupportedOperationException();
            Key key = found == null ? null : found.key.get();
            if (key != null) return key;
            if (found == null) {
                found = new Membership(group, on, source);
                connection.group(group, source, on.getIndex(), true);
                memberships.add(found);
            }
            key = new Key(this, found);
            found.key = new WeakReference<>(key);
            return key;
        }
    }

    private void drop(Membership one) {
        synchronized (memberships) {
            if (one.over) return;
            one.over = true;
            memberships.remove(one);
            try {
                connection.group(one.group, one.source, one.on.getIndex(), false);
            } catch (IOException e) {
                // The interface is gone, and the group with it.
                return;
            }
        }
    }

    protected void implCloseSelectableChannel() {
        synchronized (memberships) {
            for (Membership one : memberships) one.over = true;
            memberships.clear();
        }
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
}
