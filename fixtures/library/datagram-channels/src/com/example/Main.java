package com.example;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketAddress;
import java.net.SocketOption;
import java.net.StandardProtocolFamily;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;
import java.nio.channels.MembershipKey;
import java.util.Set;
import java.util.TreeSet;

/** Channels for datagrams, with their sockets and their groups, on this computer alone. */
public final class Main {
    private interface Work {
        Object run() throws Exception;
    }

    private interface Act {
        void run() throws Exception;
    }

    private static final class Other extends SocketAddress {}

    private static final Set<Integer> PORTS = new TreeSet<>();

    /** Without the numbers of ports, which are others each time. */
    private static String clean(Object value) {
        String text = String.valueOf(value);
        for (int port : PORTS) text = text.replace(":" + port, ":PORT").replace("=" + port, "=PORT");
        return text;
    }

    private static void show(String what, Work work) {
        try {
            System.out.println(what + ": " + clean(work.run()));
        } catch (Exception e) {
            System.out.println(what + ": " + clean(e) + (e.getCause() == null ? "" : " from " + clean(e.getCause())));
        }
    }

    private static void run(String what, Act act) {
        show(what, () -> {
            act.run();
            return "done";
        });
    }

    private static ByteBuffer of(String text) {
        return ByteBuffer.wrap(text.getBytes());
    }

    private static String text(ByteBuffer buffer) {
        buffer.flip();
        byte[] bytes = new byte[buffer.remaining()];
        buffer.get(bytes);
        buffer.clear();
        return new String(bytes);
    }

    private static InetSocketAddress here(int port) {
        return new InetSocketAddress(InetAddress.getLoopbackAddress(), port);
    }

    private static InetSocketAddress place(DatagramChannel channel) throws IOException {
        InetSocketAddress place = (InetSocketAddress) channel.getLocalAddress();
        PORTS.add(place.getPort());
        return here(place.getPort());
    }

    private static void state(String what, DatagramChannel channel) {
        System.out.println("-- " + what);
        show("open", channel::isOpen);
        show("connected", channel::isConnected);
        show("blocking", channel::isBlocking);
        show("registered", channel::isRegistered);
        show("ops", channel::validOps);
        show("local", channel::getLocalAddress);
        show("remote", channel::getRemoteAddress);
        DatagramSocket socket = channel.socket();
        show("socket same", () -> socket == channel.socket());
        show("socket channel", () -> socket.getChannel() == channel);
        show("socket bound", socket::isBound);
        show("socket connected", socket::isConnected);
        show("socket closed", socket::isClosed);
        show("socket local", socket::getLocalSocketAddress);
        show("socket local address", socket::getLocalAddress);
        show("socket local port", () -> "=" + socket.getLocalPort());
        show("socket remote", socket::getRemoteSocketAddress);
        show("socket address", socket::getInetAddress);
        show("socket port", () -> "=" + socket.getPort());
        show("socket timeout", socket::getSoTimeout);
        show("socket reuse", socket::getReuseAddress);
        show("socket broadcast", socket::getBroadcast);
    }

    private static void plain() throws Exception {
        DatagramChannel one = DatagramChannel.open();
        DatagramChannel two = DatagramChannel.open();
        state("new", one);
        show("read early", () -> one.read(of("x")));
        show("write early", () -> one.write(of("x")));
        show("read many early", () -> one.read(new ByteBuffer[] {of("x")}));
        show("write many early", () -> one.write(new ByteBuffer[] {of("x")}));
        show("read null", () -> one.read((ByteBuffer) null));
        show("write null", () -> one.write((ByteBuffer) null));
        show("receive null", () -> one.receive(null));
        show("receive read-only", () -> one.receive(of("x").asReadOnlyBuffer()));
        show("send null", () -> one.send(null, here(9)));
        show("send nowhere", () -> one.send(of("x"), null));
        show("send other", () -> one.send(of("x"), new Other()));
        show("send unresolved", () -> one.send(of("x"), InetSocketAddress.createUnresolved("nowhere", 9)));
        show("bind other", () -> one.bind(new Other()));
        show("bind unresolved", () -> one.bind(InetSocketAddress.createUnresolved("nowhere", 9)));
        show("connect null", () -> one.connect(null));
        show("connect other", () -> one.connect(new Other()));
        show("connect unresolved", () -> one.connect(InetSocketAddress.createUnresolved("nowhere", 9)));
        show("disconnect early", () -> one.disconnect() == one);
        show("bind", () -> one.bind(here(0)) == one);
        InetSocketAddress first = place(one);
        run("bind again", () -> one.bind(here(0)));
        state("bound", one);
        two.bind(null);
        InetSocketAddress second = place(two);
        state("bound to any", two);
        ByteBuffer buffer = ByteBuffer.allocate(20);
        show("send", () -> two.send(of("hello"), first));
        show("receive", () -> clean(one.receive(buffer)) + " " + text(buffer));
        ByteBuffer direct = ByteBuffer.allocateDirect(20);
        direct.put((byte) 'a').put((byte) 'b').flip().position(1);
        show("send direct", () -> one.send(direct, second) + " " + direct);
        direct.clear().limit(3);
        show("receive direct", () -> clean(two.receive(direct)) + " " + text(direct));
        show("send nothing", () -> two.send(of(""), first));
        show("receive nothing", () -> clean(one.receive(buffer)) + " " + buffer);
        show("send long", () -> two.send(of("0123456789"), first));
        ByteBuffer small = ByteBuffer.wrap(new byte[8], 2, 3);
        show("receive short", () -> clean(one.receive(small)) + " " + small + new String(small.array(), 2, 3));
        show("send long", () -> two.send(of("0123456789"), first));
        show("receive none", () -> clean(one.receive(ByteBuffer.allocate(0))));
        show("send too long", () -> two.send(ByteBuffer.allocate(70000), first));
        show("send too long direct", () -> two.send(ByteBuffer.allocateDirect(70000), first));
        ByteBuffer part = of("0123456789");
        part.position(3).limit(6);
        show("send part", () -> two.send(part.slice(), first) + " " + part);
        show("receive part", () -> clean(one.receive(buffer)) + " " + text(buffer));
        one.configureBlocking(false);
        show("receive now", () -> one.receive(buffer));
        run("connect", () -> one.connect(second));
        state("connected", one);
        run("connect again", () -> one.connect(second));
        run("bind connected", () -> one.bind(null));
        show("read now", () -> one.read(buffer));
        show("read many now", () -> one.read(new ByteBuffer[] {buffer}));
        show("write", () -> one.write(of("written")));
        show("received", () -> clean(two.receive(buffer)) + " " + text(buffer));
        show("write many", () -> one.write(new ByteBuffer[] {of("a"), of("bc"), of("def")}, 1, 2));
        show("received", () -> clean(two.receive(buffer)) + " " + text(buffer));
        // Java sends no datagram for it.
        show("write none", () -> one.write(new ByteBuffer[0]));
        show("write empty", () -> one.write(of("")));
        two.configureBlocking(false);
        show("received", () -> two.receive(buffer));
        two.configureBlocking(true);
        show("send back", () -> two.send(of("0123"), first));
        show("read empty", () -> one.read(ByteBuffer.allocate(0)));
        Thread.sleep(20);
        show("read after", () -> one.read(buffer) + " " + text(buffer));
        show("write too long", () -> one.write(ByteBuffer.allocate(70000)));
        show("write range", () -> one.write(new ByteBuffer[1], 1, 1));
        show("read range", () -> one.read(new ByteBuffer[1], 1, 1));
        show("send connected", () -> one.send(of("sent"), second));
        show("received", () -> clean(two.receive(buffer)) + " " + text(buffer));
        show("send elsewhere", () -> one.send(of("sent"), first));
        one.configureBlocking(true);
        show("send back", () -> two.send(of("0123456789"), first));
        ByteBuffer[] parts = {ByteBuffer.allocate(2), ByteBuffer.allocateDirect(3), ByteBuffer.allocate(4)};
        show("read many", () -> one.read(parts) + " " + text(parts[0]) + " " + text(parts[1]) + " " + text(parts[2]));
        show("read read-only", () -> one.read(of("x").asReadOnlyBuffer()));
        show("read many read-only", () -> one.read(new ByteBuffer[] {of("x").asReadOnlyBuffer()}));
        show("send back", () -> two.send(of("0123456789"), first));
        show("read", () -> one.read(buffer) + " " + text(buffer));
        show("send back", () -> two.send(of("again"), first));
        show("receive connected", () -> clean(one.receive(buffer)) + " " + text(buffer));
        run("disconnect", one::disconnect);
        show("disconnected", one::isConnected);
        show("same place", () -> one.getLocalAddress().equals(first));
        show("remote after", one::getRemoteAddress);
        show("write after", () -> one.write(of("x")));
        run("close", one::close);
        run("close", one::close);
        state("closed", one);
        closed("closed", one, second);
        one.socket().close();
        two.close();
        DatagramChannel three = DatagramChannel.open();
        three.connect(second);
        PORTS.add(((InetSocketAddress) three.getLocalAddress()).getPort());
        state("connected first", three);
        show("write to nobody", () -> three.write(of("x")));
        show("read from nobody", () -> three.read(buffer));
        three.close();
        DatagramChannel any = DatagramChannel.open();
        any.bind(null);
        place(any);
        show("any connects", () -> any.connect(second).getLocalAddress());
        show("any again", () -> any.disconnect().getLocalAddress());
        show("connect to port 0", () -> any.connect(here(0)).isConnected());
        any.disconnect();
        show("send to port 0", () -> any.send(of("x"), here(0)));
        any.close();
        DatagramChannel four = DatagramChannel.open();
        show("sent first", () -> four.send(of("x"), second));
        place(four);
        show("bound by it", four::getLocalAddress);
        four.close();
        DatagramChannel five = DatagramChannel.open();
        five.configureBlocking(false);
        show("receive first", () -> five.receive(buffer));
        place(five);
        show("bound by it", five::getLocalAddress);
        five.close();
        closed("not waiting", five, second);
    }

    private static void closed(String what, DatagramChannel channel, InetSocketAddress to) {
        System.out.println("-- " + what);
        show("read", () -> channel.read(of("x")));
        show("write", () -> channel.write(of("x")));
        show("read many", () -> channel.read(new ByteBuffer[] {of("x")}));
        show("write many", () -> channel.write(new ByteBuffer[] {of("x")}));
        show("receive", () -> channel.receive(of("x")));
        show("send", () -> channel.send(of("x"), to));
        show("bind", () -> channel.bind(null));
        show("connect", () -> channel.connect(to));
        show("disconnect", () -> channel.disconnect() == channel);
        show("option", () -> channel.getOption(StandardSocketOptions.SO_BROADCAST));
        show("set option", () -> channel.setOption(StandardSocketOptions.SO_BROADCAST, true));
        show("blocking", () -> channel.configureBlocking(true));
        show("join", () -> channel.join(InetAddress.getByName("ff11::1:3"), loop()));
    }

    private static NetworkInterface loop() throws IOException {
        return NetworkInterface.getByInetAddress(InetAddress.getLoopbackAddress());
    }

    private static <T> void option(DatagramChannel channel, SocketOption<T> name, T value) {
        show(name + "", () -> channel.setOption(name, value) == channel);
        show(name + "", () -> channel.getOption(name));
    }

    private static void options() throws IOException {
        try (DatagramChannel channel = DatagramChannel.open()) {
            Set<String> names = new TreeSet<>();
            for (SocketOption<?> option : channel.supportedOptions()) {
                // What zjar does not have.
                if (!option.name().equals("IP_DONTFRAGMENT") && !option.name().equals("SO_INCOMING_NAPI_ID")) names.add(option + " " + option.type().getSimpleName());
            }
            System.out.println(names);
            option(channel, StandardSocketOptions.SO_SNDBUF, 20000);
            option(channel, StandardSocketOptions.SO_RCVBUF, 30000);
            option(channel, StandardSocketOptions.SO_BROADCAST, true);
            option(channel, StandardSocketOptions.SO_REUSEADDR, true);
            option(channel, StandardSocketOptions.SO_REUSEPORT, true);
            option(channel, StandardSocketOptions.IP_TOS, 8);
            option(channel, StandardSocketOptions.IP_MULTICAST_TTL, 3);
            option(channel, StandardSocketOptions.IP_MULTICAST_LOOP, false);
            option(channel, StandardSocketOptions.IP_MULTICAST_IF, null);
            option(channel, StandardSocketOptions.IP_MULTICAST_TTL, 300);
            option(channel, StandardSocketOptions.SO_SNDBUF, -1);
            option(channel, StandardSocketOptions.TCP_NODELAY, true);
            option(channel, null, null);
            show("interface", () -> channel.setOption(StandardSocketOptions.IP_MULTICAST_IF, loop()).getOption(StandardSocketOptions.IP_MULTICAST_IF).getName());
        }
    }

    private static void sockets() throws IOException {
        DatagramChannel channel = DatagramChannel.open();
        DatagramSocket socket = channel.socket();
        run("bind other", () -> socket.bind(new Other()));
        run("bind unresolved", () -> socket.bind(InetSocketAddress.createUnresolved("nowhere", 9)));
        run("bind", () -> socket.bind(here(0)));
        InetSocketAddress own = place(channel);
        run("bind again", () -> socket.bind(null));
        run("connect null", () -> socket.connect(null));
        run("connect other", () -> socket.connect(new Other()));
        run("connect unresolved", () -> socket.connect(InetSocketAddress.createUnresolved("nowhere", 9)));
        run("connect -1", () -> socket.connect(InetAddress.getLoopbackAddress(), -1));
        run("timeout -1", () -> socket.setSoTimeout(-1));
        run("timeout", () -> socket.setSoTimeout(20));
        DatagramPacket packet = new DatagramPacket(new byte[10], 10);
        run("receive late", () -> socket.receive(packet));
        run("receive null", () -> socket.receive(null));
        run("send null", () -> socket.send(null));
        run("send nowhere", () -> socket.send(new DatagramPacket(new byte[1], 1)));
        run("send", () -> socket.send(new DatagramPacket("itself".getBytes(), 1, 4, own)));
        run("receive", () -> socket.receive(packet));
        show("received", () -> new String(packet.getData(), packet.getOffset(), packet.getLength()) + " " + packet.getSocketAddress());
        run("connect", () -> socket.connect(own));
        show("channel connected", channel::isConnected);
        run("connect again", () -> socket.connect(own));
        run("send elsewhere", () -> socket.send(new DatagramPacket(new byte[1], 1, here(9))));
        run("send connected", () -> socket.send(new DatagramPacket(new byte[3], 3)));
        packet.setLength(2);
        run("receive", () -> socket.receive(packet));
        show("length", packet::getLength);
        run("disconnect", socket::disconnect);
        run("disconnect", socket::disconnect);
        show("channel connected", channel::isConnected);
        channel.configureBlocking(false);
        run("send without waiting", () -> socket.send(new DatagramPacket(new byte[1], 1, own)));
        run("receive without waiting", () -> socket.receive(packet));
        run("send size 0", () -> socket.setSendBufferSize(0));
        run("receive size 0", () -> socket.setReceiveBufferSize(0));
        run("send size", () -> socket.setSendBufferSize(20000));
        show("send size", socket::getSendBufferSize);
        run("receive size", () -> socket.setReceiveBufferSize(30000));
        show("receive size", socket::getReceiveBufferSize);
        run("traffic 256", () -> socket.setTrafficClass(256));
        run("traffic", () -> socket.setTrafficClass(4));
        show("traffic", socket::getTrafficClass);
        run("broadcast", () -> socket.setBroadcast(false));
        show("broadcast", socket::getBroadcast);
        run("reuse", () -> socket.setReuseAddress(true));
        show("reuse", socket::getReuseAddress);
        run("close", socket::close);
        show("channel open", channel::isOpen);
        run("send", () -> socket.send(packet));
        run("receive", () -> socket.receive(packet));
        run("bind", () -> socket.bind(null));
        run("connect", () -> socket.connect(own));
        run("disconnect", socket::disconnect);
        run("timeout", () -> socket.setSoTimeout(1));
        show("timeout", socket::getSoTimeout);
        show("send size", socket::getSendBufferSize);
        run("reuse", () -> socket.setReuseAddress(true));
        show("option", () -> socket.getOption(StandardSocketOptions.SO_BROADCAST));
        show("not of a channel", () -> new DatagramSocket().getChannel());
    }

    private static void families() throws IOException {
        try (DatagramChannel four = DatagramChannel.open(StandardProtocolFamily.INET); DatagramChannel six = DatagramChannel.open(StandardProtocolFamily.INET6)) {
            show("4 to 6", () -> four.send(of("x"), new InetSocketAddress("::1", 9)));
            show("4 at 6", () -> four.bind(new InetSocketAddress("::1", 0)));
            show("4 connected to 6", () -> four.connect(new InetSocketAddress("::1", 9)));
            four.bind(null);
            place(four);
            show("4 at", four::getLocalAddress);
            six.bind(null);
            InetSocketAddress place = place(six);
            show("6 at", six::getLocalAddress);
            show("6 to 4", () -> four.send(of("x"), place));
            show("got", () -> six.receive(ByteBuffer.allocate(3)));
            show("6 to 6", () -> six.send(of("x"), new InetSocketAddress("::1", place.getPort())));
            show("got", () -> six.receive(ByteBuffer.allocate(3)));
            show("4 in 6", () -> four.join(InetAddress.getByName("ff11::1:3"), loop()));
        }
        show("family of nobody", () -> DatagramChannel.open(() -> "mine"));
        show("no family", () -> DatagramChannel.open(null).isOpen());
    }

    private static void key(MembershipKey key, DatagramChannel channel) {
        show("key", () -> key.isValid() + " " + key.group() + " " + key.networkInterface().getName() + " " + key.sourceAddress() + " " + (key.channel() == channel));
        show("key string", key::toString);
    }

    private static void groups() throws Exception {
        NetworkInterface loop = loop();
        InetAddress group = InetAddress.getByName("239.1.2.3");
        InetAddress other = InetAddress.getByName("239.1.2.4");
        InetAddress me = InetAddress.getByName("127.0.0.1");
        InetAddress nobody = InetAddress.getByName("127.0.0.2");
        ByteBuffer buffer = ByteBuffer.allocate(20);
        DatagramChannel channel = DatagramChannel.open(StandardProtocolFamily.INET);
        DatagramChannel sender = DatagramChannel.open(StandardProtocolFamily.INET);
        channel.setOption(StandardSocketOptions.SO_REUSEADDR, true).bind(new InetSocketAddress(0));
        channel.configureBlocking(false);
        sender.setOption(StandardSocketOptions.IP_MULTICAST_IF, loop).bind(new InetSocketAddress(me, 0));
        place(sender);
        InetSocketAddress place = new InetSocketAddress(group, place(channel).getPort());
        Work got = () -> {
            sender.send(of("to all"), place);
            for (int i = 0; i < 20; i++) {
                SocketAddress from = channel.receive(buffer);
                if (from != null) return from + " " + text(buffer);
                Thread.sleep(2);
            }
            return "nothing";
        };
        show("before", got);
        MembershipKey key = channel.join(group, loop);
        key(key, channel);
        show("joined", got);
        show("again", () -> channel.join(group, loop) == key);
        show("with a sender", () -> channel.join(group, loop, me));
        show("block", () -> key.block(me) == key);
        show("blocked", got);
        show("block again", () -> key.block(me) == key);
        show("block another", () -> key.block(nobody) == key);
        show("unblock", () -> key.unblock(me) == key);
        show("unblocked", got);
        show("unblock again", () -> key.unblock(me));
        show("block any", () -> key.block(InetAddress.getByName("0.0.0.0")));
        show("block group", () -> key.block(group));
        show("block of IPv6", () -> key.block(InetAddress.getByName("::1")));
        run("drop", key::drop);
        run("drop", key::drop);
        key(key, channel);
        show("dropped", got);
        show("block dropped", () -> key.block(me));
        show("unblock dropped", () -> key.unblock(me));
        show("no group", () -> channel.join(null, loop));
        show("no sender", () -> channel.join(group, loop, null));
        show("not a group", () -> channel.join(me, loop));
        show("any sender", () -> channel.join(group, loop, InetAddress.getByName("0.0.0.0")));
        show("a group sends", () -> channel.join(group, loop, other));
        show("sender of IPv6", () -> channel.join(group, loop, InetAddress.getByName("::1")));
        MembershipKey mine = channel.join(group, loop, me);
        key(mine, channel);
        show("from me", got);
        show("from me again", () -> channel.join(group, loop, me) == mine);
        show("from all", () -> channel.join(group, loop));
        show("block of one", () -> mine.block(me));
        MembershipKey theirs = channel.join(group, loop, nobody);
        key(theirs, channel);
        mine.drop();
        key(mine, channel);
        show("from another", got);
        theirs.drop();
        MembershipKey last = channel.join(other, loop);
        run("close", channel::close);
        key(last, channel);
        run("drop closed", last::drop);
        show("block closed", () -> last.block(me));
        sender.close();
        InetAddress wide = InetAddress.getByName("ff11::1:3");
        InetAddress six = InetAddress.getByName("::1");
        DatagramChannel both = DatagramChannel.open();
        MembershipKey seven = both.join(wide, loop);
        key(seven, both);
        show("the same", () -> both.join(wide, loop) == seven);
        show("with a sender", () -> both.join(wide, loop, six));
        show("block", () -> seven.block(six));
        seven.drop();
        show("with a sender", () -> both.join(wide, loop, six));
        show("IPv4", () -> both.join(group, loop).isValid());
        show("IPv4 again", () -> both.join(group, loop).isValid());
        show("IPv4 with a sender", () -> both.join(other, loop, me).isValid());
        both.close();
    }

    public static void main(String[] args) throws Exception {
        plain();
        options();
        sockets();
        families();
        groups();
    }
}
