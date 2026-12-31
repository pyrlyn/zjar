package com.example;

import java.io.IOException;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.StandardProtocolFamily;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.NetworkChannel;
import java.nio.channels.SelectionKey;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.channels.spi.SelectorProvider;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.TreeSet;

/** Every method of a channel of a socket, and of one of a server, in each state. */
public final class Main {
    interface Call {
        Object get() throws Exception;
    }

    interface Act {
        void run() throws Exception;
    }

    private static final class Other extends SocketAddress {
        private static final long serialVersionUID = 1;
    }

    /** Ports are different in each run. */
    private static String plain(Object value) {
        String text = String.valueOf(value);
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean port = i > 0 && (text.charAt(i - 1) == ':' || text.charAt(i - 1) == '=') && c >= '1' && c <= '9';
            int end = i;
            while (end < text.length() && Character.isDigit(text.charAt(end))) end++;
            if (port && end - i >= 4) {
                all.append("PORT");
                i = end - 1;
            } else {
                all.append(c);
            }
        }
        return all.toString();
    }

    private static void show(String what, Call call) {
        String text;
        try {
            text = plain(call.get());
        } catch (Exception e) {
            text = plain(e) + (e.getCause() == null ? "" : " from " + plain(e.getCause()));
        }
        System.out.println(what + ": " + text);
    }

    private static void run(String what, Act act) {
        show(what, () -> {
            act.run();
            return "done";
        });
    }

    private static ByteBuffer of(String text) {
        return ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
    }

    private static String text(ByteBuffer buffer) {
        ByteBuffer copy = buffer.duplicate();
        copy.flip();
        return StandardCharsets.UTF_8.decode(copy).toString();
    }

    private static InetSocketAddress here(int port) {
        return new InetSocketAddress(InetAddress.getLoopbackAddress(), port);
    }

    private static String options(NetworkChannel channel) {
        TreeSet<String> names = new TreeSet<>();
        channel.supportedOptions().forEach(option -> {
            // What zjar does not have.
            if (!option.name().startsWith("TCP_KEEP") && !option.name().equals("SO_OOBINLINE")) names.add(option.name() + " " + option.type().getSimpleName());
        });
        return names.toString();
    }

    private static void about(String state, SocketChannel channel) {
        show(state + " toString", channel::toString);
        show(state + " open", () -> channel.isOpen() + " " + channel.isConnected() + " " + channel.isConnectionPending() + " " + channel.isBlocking() + " " + channel.isRegistered() + " " + channel.validOps());
        show(state + " local", channel::getLocalAddress);
        show(state + " remote", channel::getRemoteAddress);
        show(state + " read", () -> channel.read(ByteBuffer.allocate(0)));
        show(state + " read none", () -> channel.read((ByteBuffer) null));
        show(state + " read all", () -> channel.read(new ByteBuffer[] {ByteBuffer.allocate(0)}));
        show(state + " read range", () -> channel.read(new ByteBuffer[1], 1, 1));
        show(state + " read only", () -> channel.read(ByteBuffer.allocate(3).asReadOnlyBuffer()));
        show(state + " write", () -> channel.write(ByteBuffer.allocate(0)));
        show(state + " write none", () -> channel.write((ByteBuffer) null));
        show(state + " write all", () -> channel.write(new ByteBuffer[] {ByteBuffer.allocate(0)}));
        show(state + " write range", () -> channel.write(new ByteBuffer[1], -1, 1));
        show(state + " connect null", () -> channel.connect(null));
        show(state + " connect other", () -> channel.connect(new Other()));
        show(state + " connect unresolved", () -> channel.connect(InetSocketAddress.createUnresolved("nowhere", 9)));
        show(state + " finish", channel::finishConnect);
        show(state + " option", () -> channel.getOption(StandardSocketOptions.TCP_NODELAY));
        show(state + " option null", () -> channel.getOption(null));
        show(state + " option unknown", () -> channel.getOption(StandardSocketOptions.IP_MULTICAST_TTL));
        show(state + " set option", () -> channel.setOption(StandardSocketOptions.TCP_NODELAY, true) == channel);
        show(state + " set option null", () -> channel.setOption(StandardSocketOptions.TCP_NODELAY, null) == channel);
        show(state + " set no option", () -> channel.setOption(null, true) == channel);
        show(state + " set option unknown", () -> channel.setOption(StandardSocketOptions.SO_BROADCAST, true) == channel);
        show(state + " options", () -> options(channel));
        show(state + " socket", () -> channel.socket() == channel.socket() && channel.socket().getChannel() == channel);
        show(state + " key", () -> channel.keyFor(null));
        show(state + " provider", () -> channel.provider() == SelectorProvider.provider());
        show(state + " lock", () -> channel.blockingLock() != null && channel.blockingLock() == channel.blockingLock());
    }

    private static void about(String state, ServerSocketChannel channel) {
        show(state + " toString", channel::toString);
        show(state + " open", () -> channel.isOpen() + " " + channel.isBlocking() + " " + channel.isRegistered() + " " + channel.validOps());
        show(state + " local", channel::getLocalAddress);
        show(state + " option", () -> channel.getOption(StandardSocketOptions.SO_REUSEADDR));
        show(state + " option unknown", () -> channel.getOption(StandardSocketOptions.TCP_NODELAY));
        show(state + " option null", () -> channel.getOption(null));
        show(state + " set option", () -> channel.setOption(StandardSocketOptions.SO_RCVBUF, 20000) == channel);
        show(state + " set option null", () -> channel.setOption(StandardSocketOptions.SO_RCVBUF, null) == channel);
        show(state + " set option negative", () -> channel.setOption(StandardSocketOptions.SO_RCVBUF, -1) == channel);
        show(state + " set option unknown", () -> channel.setOption(StandardSocketOptions.SO_LINGER, 1) == channel);
        show(state + " options", () -> options(channel));
        show(state + " socket", () -> channel.socket() == channel.socket() && channel.socket().getChannel() == channel);
        show(state + " socket is", () -> channel.socket() + " " + channel.socket().isBound() + " " + channel.socket().isClosed() + " " + channel.socket().getInetAddress() + " " + channel.socket().getLocalSocketAddress() + " " + Math.min(channel.socket().getLocalPort(), 1));
    }

    private static void about(String state, Socket socket) {
        show(state + " toString", socket::toString);
        show(state + " is", () -> socket.isConnected() + " " + socket.isBound() + " " + socket.isClosed() + " " + socket.isInputShutdown() + " " + socket.isOutputShutdown());
        show(state + " address", () -> socket.getInetAddress() + " " + Math.min(socket.getPort(), 1) + " " + socket.getLocalAddress() + " " + Math.min(socket.getLocalPort(), 1));
        show(state + " addresses", () -> socket.getRemoteSocketAddress() + " " + socket.getLocalSocketAddress());
        show(state + " timeout", socket::getSoTimeout);
        run(state + " set timeout", () -> socket.setSoTimeout(100));
        run(state + " set timeout -1", () -> socket.setSoTimeout(-1));
        show(state + " no delay", socket::getTcpNoDelay);
        run(state + " set no delay", () -> socket.setTcpNoDelay(false));
        show(state + " linger", socket::getSoLinger);
        run(state + " set linger", () -> socket.setSoLinger(true, 3));
        run(state + " set linger -1", () -> socket.setSoLinger(true, -1));
        run(state + " set no linger", () -> socket.setSoLinger(false, 3));
        show(state + " keep alive", socket::getKeepAlive);
        run(state + " set send size", () -> socket.setSendBufferSize(0));
        run(state + " set receive size", () -> socket.setReceiveBufferSize(0));
        run(state + " set traffic", () -> socket.setTrafficClass(256));
        show(state + " reuse", socket::getReuseAddress);
        show(state + " inline", socket::getOOBInline);
        run(state + " bind", () -> socket.bind(null));
        run(state + " connect null", () -> socket.connect(null));
        run(state + " connect -1", () -> socket.connect(here(1), -1));
        run(state + " connect other", () -> socket.connect(new Other()));
        run(state + " connect unresolved", () -> socket.connect(InetSocketAddress.createUnresolved("nowhere", 9)));
        show(state + " in", () -> socket.getInputStream() == socket.getInputStream());
        show(state + " out", () -> socket.getOutputStream() != null);
        show(state + " option", () -> socket.getOption(StandardSocketOptions.TCP_NODELAY));
        show(state + " option unknown", () -> socket.getOption(StandardSocketOptions.IP_MULTICAST_TTL));
    }

    private static void states() throws IOException {
        try (ServerSocketChannel server = ServerSocketChannel.open()) {
            about("new server", server);
            show("accept", server::accept);
            show("bind other", () -> server.bind(new Other()));
            show("bind unresolved", () -> server.bind(InetSocketAddress.createUnresolved("nowhere", 9)));
            show("bind", () -> server.bind(here(0)) == server);
            about("bound server", server);
            show("bind again", () -> server.bind(null));
            show("bind again other", () -> server.bind(new Other(), 3));

            SocketChannel client = SocketChannel.open();
            about("new", client);
            show("shut input", client::shutdownInput);
            show("shut output", client::shutdownOutput);
            show("client bind other", () -> client.bind(new Other()));
            show("client bind", () -> client.bind(here(0)) == client);
            show("client bind again", () -> client.bind(null));
            about("bound", client);
            show("connect", () -> client.connect(server.getLocalAddress()));
            about("connected", client);
            show("client bind when connected", () -> client.bind(null));
            show("connect again", () -> client.connect(server.getLocalAddress()));

            SocketChannel other = server.accept();
            about("accepted", other);
            show("same", () -> other.getRemoteAddress().equals(client.getLocalAddress()) + " " + other.getLocalAddress().equals(client.getRemoteAddress()));
            ByteBuffer some = ByteBuffer.allocate(20);
            show("write", () -> client.write(of("some bytes")));
            show("read", () -> other.read(some) + " " + text(some) + " " + some);
            show("write many", () -> other.write(new ByteBuffer[] {of("one"), of(""), of("two"), of("three")}));
            ByteBuffer[] parts = {ByteBuffer.allocate(2), ByteBuffer.allocate(0), ByteBuffer.allocate(6), ByteBuffer.allocate(20)};
            show("read many", () -> client.read(parts) + " " + text(parts[0]) + " " + text(parts[2]) + " " + text(parts[3]));
            show("write some", () -> other.write(new ByteBuffer[] {of("one"), of("two"), of("three")}, 1, 1));
            show("read some", () -> client.read(some) + " " + text(some));
            ByteBuffer hidden = ByteBuffer.allocateDirect(10);
            hidden.position(2);
            show("write read-only", () -> client.write(of("abcdef").asReadOnlyBuffer()));
            show("read direct", () -> other.read(hidden) + " " + hidden.position() + " " + (char) hidden.get(2));

            show("shut output", () -> client.shutdownOutput() == client);
            show("shut output again", () -> client.shutdownOutput() == client);
            about("half", client);
            show("read end", () -> other.read(some));
            show("read end none", () -> other.read(ByteBuffer.allocate(0)));
            show("write after end", () -> other.write(of("late")));
            some.clear();
            show("read after end", () -> client.read(some) + " " + text(some));
            show("shut input", () -> client.shutdownInput() == client);
            show("shut input again", () -> client.shutdownInput() == client);
            about("shut", client);
            client.close();
            client.close();
            about("closed", client);
            show("shut closed input", client::shutdownInput);
            show("shut closed output", client::shutdownOutput);
            show("bind closed", () -> client.bind(null));
            show("block closed", () -> client.configureBlocking(false));
            other.close();
            server.close();
            about("closed server", server);
            show("accept closed", server::accept);
            show("bind closed", () -> server.bind(null));
        }
    }

    private static void sockets() throws IOException {
        try (ServerSocketChannel channel = ServerSocketChannel.open(); SocketChannel client = SocketChannel.open()) {
            ServerSocket server = channel.socket();
            about("new socket", client.socket());
            show("server accept", server::accept);
            run("server bind", () -> server.bind(here(0), 7));
            run("server bind again", () -> server.bind(null));
            show("server timeout", server::getSoTimeout);
            run("server set timeout", () -> server.setSoTimeout(50));
            show("server accept late", server::accept);
            run("connect", () -> client.socket().connect(server.getLocalSocketAddress(), 5000));
            run("connect again", () -> client.socket().connect(server.getLocalSocketAddress()));
            Socket other = server.accept();
            about("socket", client.socket());
            show("accepted", () -> other.getChannel() != null && other.getChannel().isConnected());
            other.getOutputStream().write("hello".getBytes());
            byte[] bytes = new byte[10];
            show("socket read", () -> client.socket().getInputStream().read(bytes) + " " + new String(bytes, 0, 5));
            show("socket available", () -> client.socket().getInputStream().available());
            show("socket read late", () -> client.socket().getInputStream().read());
            show("still open", client::isOpen);
            client.configureBlocking(false);
            show("read without waiting", () -> client.socket().getInputStream().read());
            show("write without waiting", () -> {
                client.socket().getOutputStream().write(1);
                return "written";
            });
            run("socket connect without waiting", () -> client.socket().connect(server.getLocalSocketAddress()));
            channel.configureBlocking(false);
            show("accept without waiting", server::accept);
            show("accept nobody", channel::accept);
            run("socket shut", () -> client.socket().shutdownOutput());
            show("socket is shut", () -> client.socket().isOutputShutdown());
            run("socket shut again", () -> client.socket().shutdownOutput());
            run("socket close", () -> client.socket().close());
            about("closed socket", client.socket());
            show("closed with it", client::isOpen);
            other.close();
            run("server close", server::close);
            show("server closed", channel::isOpen);
            show("closed accept", server::accept);
            show("closed server", server::toString);
        }
        try (ServerSocket plain = new ServerSocket(); Socket socket = new Socket()) {
            show("no channel", () -> plain.getChannel() + " " + socket.getChannel());
        }
    }

    /** Those where a channel that waits throws something else than one that does not. */
    private static void waiting() throws IOException {
        for (boolean waits : new boolean[] {true, false}) {
            String is = waits ? "waiting " : "not waiting ";
            ServerSocketChannel server = ServerSocketChannel.open().bind(here(0));
            SocketAddress place = server.getLocalAddress();
            SocketChannel client = SocketChannel.open(place);
            SocketChannel other = server.accept();
            SocketChannel fresh = SocketChannel.open();
            client.configureBlocking(waits);
            server.configureBlocking(waits);
            fresh.configureBlocking(waits);
            show(is + "blocks again", () -> client.configureBlocking(waits).isBlocking());
            show(is + "not connected", () -> fresh.write(of("x")));
            show(is + "not pending", fresh::finishConnect);
            client.shutdownOutput();
            show(is + "half write", () -> client.write(of("x")));
            show(is + "half write nothing", () -> client.write(of("")));
            show(is + "half write many", () -> client.write(new ByteBuffer[] {of("x")}));
            client.close();
            server.close();
            fresh.close();
            show(is + "closed read", () -> client.read(of("x")));
            show(is + "closed write", () -> client.write(of("x")));
            show(is + "closed accept", server::accept);
            show(is + "closed finish", client::finishConnect);
            show(is + "fresh closed finish", fresh::finishConnect);
            show(is + "closed connect", () -> client.connect(place));
            show(is + "fresh closed connect", () -> fresh.connect(place));
            show(is + "fresh closed read", () -> fresh.read(of("x")));
            show(is + "fresh closed string", fresh::toString);
            run(is + "closed socket connect", () -> client.socket().connect(place));
            run(is + "fresh closed socket connect", () -> fresh.socket().connect(place, 100));
            show(is + "closed server accept", () -> server.socket().accept());
            run(is + "closed server bind", () -> server.socket().bind(null));
            other.close();
        }
    }

    private static void more() throws IOException {
        ServerSocketChannel channel = ServerSocketChannel.open();
        ServerSocket server = channel.socket();
        run("server bind other", () -> server.bind(new Other()));
        run("server bind unresolved", () -> server.bind(InetSocketAddress.createUnresolved("nowhere", 9)));
        run("server timeout -1", () -> server.setSoTimeout(-1));
        run("server size 0", () -> server.setReceiveBufferSize(0));
        run("server size", () -> server.setReceiveBufferSize(30000));
        show("server get size", server::getReceiveBufferSize);
        run("server reuse", () -> server.setReuseAddress(false));
        show("server get reuse", server::getReuseAddress);
        show("server option", () -> server.getOption(StandardSocketOptions.SO_REUSEADDR));
        show("server set option", () -> server.setOption(StandardSocketOptions.SO_REUSEADDR, true) == server);
        run("server bind any", () -> server.bind(null));
        show("server any", () -> server + " " + server.getInetAddress() + " " + server.getLocalSocketAddress());
        SocketChannel client = SocketChannel.open();
        Socket socket = client.socket();
        run("urgent early", () -> socket.sendUrgentData(1));
        run("shut early", socket::shutdownInput);
        run("socket bind other", () -> socket.bind(new Other()));
        run("socket bind unresolved", () -> socket.bind(InetSocketAddress.createUnresolved("nowhere", 9)));
        run("connect", () -> socket.connect(here(server.getLocalPort())));
        Socket other = server.accept();
        show("accepted channel", () -> other.getChannel().isBlocking());
        var in = socket.getInputStream();
        var out = socket.getOutputStream();
        run("urgent", () -> socket.sendUrgentData(1));
        run("out", () -> out.write(new byte[] {1, 2, 3}, 1, 2));
        run("out nothing", () -> out.write(new byte[0]));
        run("out range", () -> out.write(new byte[3], 2, 2));
        run("out null", () -> out.write(null, 0, 0));
        show("other in", () -> other.getInputStream().readNBytes(2).length);
        show("in nothing", () -> in.read(new byte[0]));
        show("in range", () -> in.read(new byte[3], 2, 2));
        run("shut input", socket::shutdownInput);
        run("shut input again", socket::shutdownInput);
        show("in after", in::read);
        show("in available", in::available);
        show("get in after", socket::getInputStream);
        run("shut output", socket::shutdownOutput);
        run("out after", () -> out.write(1));
        show("get out after", socket::getOutputStream);
        run("urgent after", () -> socket.sendUrgentData(1));
        run("in close", in::close);
        show("client open", client::isOpen);
        show("in closed", in::read);
        show("in closed available", in::available);
        run("out closed", () -> out.write(1));
        run("urgent closed", () -> socket.sendUrgentData(1));
        run("shut closed", socket::shutdownInput);
        run("shut closed output", socket::shutdownOutput);
        run("close closed", socket::close);
        other.close();
        server.close();
        run("closed server bind other", () -> server.bind(new Other()));
        run("closed server timeout", () -> server.setSoTimeout(1));
        show("closed server get timeout", server::getSoTimeout);
        run("closed server size", () -> server.setReceiveBufferSize(30000));
        show("closed server get size", server::getReceiveBufferSize);
        run("closed server reuse", () -> server.setReuseAddress(false));
        show("closed server get reuse", server::getReuseAddress);
        show("closed server option", () -> server.getOption(StandardSocketOptions.SO_REUSEADDR));
    }

    private static void later() throws Exception {
        int gone;
        try (ServerSocketChannel server = ServerSocketChannel.open().bind(here(0)); SocketChannel client = SocketChannel.open()) {
            gone = ((InetSocketAddress) server.getLocalAddress()).getPort();
            server.configureBlocking(false);
            show("nobody", server::accept);
            client.configureBlocking(false);
            boolean done = client.connect(server.getLocalAddress());
            if (!done) {
                show("pending", () -> client.isConnected() + " " + client.connect(server.getLocalAddress()));
                while (!client.finishConnect()) Thread.sleep(1);
            } else {
                System.out.println("pending: java.nio.channels.ConnectionPendingException");
            }
            show("finished", () -> client.isConnected() + " " + client.isConnectionPending() + " " + client.finishConnect());
            SocketChannel other;
            while ((other = server.accept()) == null) Thread.sleep(1);
            SocketChannel accepted = other;
            show("accepted blocks", accepted::isBlocking);
            show("nothing", () -> client.read(ByteBuffer.allocate(4)) + " " + client.read(new ByteBuffer[] {ByteBuffer.allocate(4)}));
            byte[] many = new byte[3 << 20];
            for (int i = 0; i < many.length; i++) many[i] = (byte) (i * 31 >> 3);
            ByteBuffer from = ByteBuffer.wrap(many);
            ByteBuffer to = ByteBuffer.allocate(many.length);
            boolean full = false;
            while (to.hasRemaining()) {
                while (from.hasRemaining() && client.write(from) > 0) continue;
                full |= from.hasRemaining();
                accepted.read(to);
            }
            System.out.println("many: " + full + " " + Arrays.equals(many, to.array()));
            show("block", () -> client.configureBlocking(true) == client && client.isBlocking());
            accepted.setOption(StandardSocketOptions.SO_LINGER, 0);
            client.write(of("x"));
            accepted.close();
            show("reset", () -> {
                Thread.sleep(20);
                return client.read(ByteBuffer.allocate(4));
            });
            show("reset again", () -> client.read(ByteBuffer.allocate(4)));
            show("broken", () -> {
                for (int i = 0; i < 100; i++) client.write(of("y"));
                return "written";
            });
        }
        SocketChannel refused = SocketChannel.open();
        show("refused", () -> refused.connect(here(gone)));
        show("refused open", refused::isOpen);
        show("refused by open", () -> SocketChannel.open(here(gone)));
        SocketChannel late = SocketChannel.open();
        late.configureBlocking(false);
        show("refused later", () -> {
            late.connect(here(gone));
            while (!late.finishConnect()) Thread.sleep(1);
            return "connected";
        });
        show("refused later open", late::isOpen);
    }

    /** On all addresses. macOS can give it a port that another program has on 127.0.0.1 alone, and that one would get the connections. */
    private static ServerSocketChannel everywhere() throws IOException {
        while (true) {
            ServerSocketChannel all = ServerSocketChannel.open(StandardProtocolFamily.INET6).bind(null);
            try (ServerSocketChannel other = ServerSocketChannel.open().bind(here(((InetSocketAddress) all.getLocalAddress()).getPort()))) {
                return all;
            } catch (BindException e) {
                all.close();
            }
        }
    }

    private static void families() throws IOException {
        try (ServerSocketChannel four = ServerSocketChannel.open(StandardProtocolFamily.INET); ServerSocketChannel six = everywhere(); ServerSocketChannel any = ServerSocketChannel.open()) {
            show("four", () -> four.bind(null).getLocalAddress());
            show("six", () -> six.getLocalAddress());
            show("any", () -> any.bind(new InetSocketAddress(0)).getLocalAddress());
            show("any socket", () -> any.socket() + " " + any.socket().getInetAddress());
            show("four server", four::toString);
            int port = ((InetSocketAddress) six.getLocalAddress()).getPort();
            try (SocketChannel client = SocketChannel.open(new InetSocketAddress("::1", port)); SocketChannel other = six.accept()) {
                show("by six", () -> client + " " + other);
                show("by six socket", () -> client.socket() + " " + client.socket().getLocalSocketAddress());
            }
            try (SocketChannel client = SocketChannel.open(new InetSocketAddress("0.0.0.0", port)); SocketChannel other = six.accept()) {
                show("by any", () -> !client.getLocalAddress().equals(other.getLocalAddress()));
            }
            try (SocketChannel client = SocketChannel.open(here(((InetSocketAddress) four.getLocalAddress()).getPort())); SocketChannel other = four.accept()) {
                show("by four", () -> client + " " + other);
            }
        }
        try (SocketChannel four = SocketChannel.open(StandardProtocolFamily.INET); ServerSocketChannel server = ServerSocketChannel.open(StandardProtocolFamily.INET)) {
            show("six with four", () -> four.connect(new InetSocketAddress("::1", 9)));
            show("bind six with four", () -> four.bind(new InetSocketAddress("::1", 0)));
            show("server six with four", () -> server.bind(new InetSocketAddress("::1", 0)));
            show("four bound", () -> four.bind(null));
        }
        show("no family", () -> SocketChannel.open((StandardProtocolFamily) null));
        show("no server family", () -> ServerSocketChannel.open(null));
        show("own family", () -> SocketChannel.open(() -> "mine"));
        show("own server family", () -> ServerSocketChannel.open(() -> "mine"));
        show("families", () -> Arrays.toString(StandardProtocolFamily.values()));
        show("no address", () -> SocketChannel.open((SocketAddress) null));
        show("other address", () -> SocketChannel.open(new Other()));
    }

    private static void streams() throws IOException {
        try (ServerSocketChannel server = ServerSocketChannel.open().bind(here(0)); SocketChannel client = SocketChannel.open(server.getLocalAddress()); SocketChannel other = server.accept()) {
            var writer = Channels.newWriter(client, StandardCharsets.UTF_8);
            writer.write("first line\nsecond line\n");
            writer.flush();
            client.shutdownOutput();
            var lines = new java.io.BufferedReader(Channels.newReader(other, StandardCharsets.UTF_8));
            show("lines", () -> lines.readLine() + "|" + lines.readLine() + "|" + lines.readLine());
            other.configureBlocking(false);
            show("stream without waiting", () -> Channels.newInputStream(other).read());
        }
    }

    public static void main(String[] args) throws Exception {
        states();
        sockets();
        waiting();
        more();
        later();
        families();
        streams();
        System.out.println(SelectionKey.OP_READ + " " + SelectionKey.OP_WRITE + " " + SelectionKey.OP_CONNECT + " " + SelectionKey.OP_ACCEPT);
    }
}
