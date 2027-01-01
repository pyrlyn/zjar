package java.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Through a SOCKS proxy: RFC 1928 and 1929, or version 4. Without one that the program gave, the `ProxySelector` says which one, if any. */
final class Socks extends Way {
    private static final int USER = 1; // SystemValues.USER
    private static final int LONGEST = 255;

    /** Null as long as the selector was not asked, or none of its proxies was there. */
    private InetSocketAddress proxy;

    Socks(Proxy given) {
        proxy = given == null ? null : (InetSocketAddress) given.address();
    }

    /** One of the texts of `SystemValues`, whatever the program made of the property. */
    private static native String text(int which);

    @Override
    InetSocketAddress connect(Socket socket, InetSocketAddress to, int timeout) throws IOException {
        if (to.isUnresolved() && to.getHostString().length() > LONGEST) throw new SocketException("SOCKS: host name is too long");
        long end = timeout == 0 ? 0 : System.currentTimeMillis() + timeout;
        if (proxy != null) {
            try {
                reach(socket, proxy, end);
            } catch (IOException e) {
                throw new SocketException(e.getMessage());
            }
        } else {
            proxy = select(socket, to, end);
            if (proxy == null) return super.connect(socket, to, left(end));
        }
        new Talk(socket.connection, proxy, to, end).ask();
        return to;
    }

    /** Connects to the first proxy that is there. Returns null if there should be none. */
    private InetSocketAddress select(Socket socket, InetSocketAddress to, long end) throws IOException {
        ProxySelector selector = ProxySelector.getDefault();
        if (selector == null) return null;
        URI uri = uri(to);
        List<Proxy> all;
        try {
            all = selector.select(uri);
        } catch (IllegalArgumentException e) {
            throw new IOException("Failed to select a proxy", e);
        }
        if (all == null) throw new NullPointerException("Cannot invoke \"java.util.List.iterator()\" because the return value of \"java.net.ProxySelector.select(java.net.URI)\" is null");
        IOException last = null;
        for (Proxy one : all) {
            if (one == null || one.type() != Proxy.Type.SOCKS) return null;
            InetSocketAddress proxy = (InetSocketAddress) one.address();
            try {
                reach(socket, proxy, end);
                return proxy;
            } catch (IOException e) {
                selector.connectFailed(uri, proxy, e);
                last = e;
            }
        }
        if (last == null) return null;
        throw new SocketException("Can't connect to SOCKS proxy:" + last.getMessage());
    }

    private void reach(Socket socket, InetSocketAddress proxy, long end) throws IOException {
        super.connect(socket, new InetSocketAddress(proxy.getHostString(), proxy.getPort()), left(end));
    }

    /** What the selector is asked about. */
    private static URI uri(InetSocketAddress to) {
        String host = to.getHostString();
        if (to.getAddress() instanceof Inet6Address && host.indexOf(':') >= 0) host = "[" + host + "]";
        StringBuilder text = new StringBuilder("socket://");
        for (byte one : host.getBytes(StandardCharsets.UTF_8)) {
            boolean plain = one >= '0' && one <= '9' || one >= 'A' && one <= 'Z' || one >= 'a' && one <= 'z' || one > 0 && "/@:&+,!$'()*~_-.".indexOf(one) >= 0;
            if (plain) text.append((char) one);
            else text.append('%').append(Character.forDigit(one >> 4 & 15, 16)).append(Character.forDigit(one & 15, 16));
        }
        try {
            return new URI(text.append(':').append(to.getPort()).toString());
        } catch (URISyntaxException e) {
            return null;
        }
    }

    private static int left(long end) throws SocketTimeoutException {
        if (end == 0) return 0;
        long left = end - System.currentTimeMillis();
        if (left <= 0) throw new SocketTimeoutException();
        return (int) left;
    }

    /** What is said to one proxy. */
    private record Talk(Connection connection, InetSocketAddress proxy, InetSocketAddress to, long end) {
        private void ask() throws IOException {
            if ("4".equals(System.getProperty("socksProxyVersion"))) {
                askOld();
                return;
            }
            say(new byte[] {5, 2, 0, 2}); // no password, or one
            byte[] answer = hear(2);
            if (answer[0] != 5) {
                askOld();
                return;
            }
            if (answer[1] == -1) throw new SocketException("SOCKS : No acceptable methods");
            if (answer[1] == 2) logIn();
            else if (answer[1] != 0) throw new SocketException("SOCKS : authentication failed");
            ByteArrayOutputStream request = new ByteArrayOutputStream();
            request.writeBytes(new byte[] {5, 1, 0});
            if (to.isUnresolved()) {
                request.write(3);
                add(request, to.getHostString());
            } else {
                byte[] address = to.getAddress().getAddress();
                request.write(address.length == 4 ? 1 : 4);
                request.writeBytes(address);
            }
            request.write(to.getPort() >> 8);
            request.write(to.getPort());
            say(request.toByteArray());
            answer = hear(4);
            String problem = switch (answer[1]) {
                case 1 -> "SOCKS server general failure";
                case 2 -> "SOCKS: Connection not allowed by ruleset";
                case 3 -> "SOCKS: Network unreachable";
                case 4 -> "SOCKS: Host unreachable";
                case 5 -> "SOCKS: Connection refused";
                case 6 -> "SOCKS: TTL expired";
                case 7 -> "SOCKS: Command not supported";
                case 8 -> "SOCKS: address type not supported";
                default -> null;
            };
            if (problem != null) throw refused(problem);
            if (answer[1] != 0) return; // Java takes any other one as well
            switch (answer[3]) { // the address of the proxy's side, which nobody asks for
                case 1 -> hear(4 + 2);
                case 3 -> hear((hear(1)[0] & 0xFF) + 2);
                case 4 -> hear(16 + 2);
                default -> throw refused("Reply from SOCKS server contains wrong code");
            }
        }

        private void logIn() throws IOException {
            String host = proxy.getHostString();
            PasswordAuthentication words = Authenticator.requestPasswordAuthentication(host, InetAddress.getByName(host), proxy.getPort(), "SOCKS5", "SOCKS authentication", null);
            String user = words == null ? text(USER) : words.getUserName();
            String password = words == null ? "" : new String(words.getPassword());
            if (user.length() > LONGEST) throw new SocketException("SOCKS: username is too long");
            if (password.length() > LONGEST) throw new SocketException("SOCKS: password is too long");
            ByteArrayOutputStream message = new ByteArrayOutputStream();
            message.write(1);
            add(message, user);
            add(message, password);
            say(message.toByteArray());
            if (hear(2)[1] != 0) throw refused("SOCKS : authentication failed");
        }

        /** Version 4. */
        private void askOld() throws IOException {
            if (to.isUnresolved()) throw new UnknownHostException(to.toString());
            byte[] address = to.getAddress().getAddress();
            if (address.length != 4) throw new SocketException("SOCKS V4 requires IPv4 only addresses");
            ByteArrayOutputStream request = new ByteArrayOutputStream();
            request.writeBytes(new byte[] {4, 1, (byte) (to.getPort() >> 8), (byte) to.getPort()});
            request.writeBytes(address);
            request.writeBytes(text(USER).getBytes(StandardCharsets.ISO_8859_1));
            request.write(0);
            say(request.toByteArray());
            byte[] answer = hear(8);
            if (answer[0] != 0 && answer[0] != 4) throw new SocketException("Reply from SOCKS server has bad version");
            switch (answer[1]) {
                case 0x5A -> {}
                case 0x5B -> throw refused("SOCKS request rejected");
                case 0x5C -> throw refused("SOCKS server couldn't reach destination");
                case 0x5D -> throw refused("SOCKS authentication failed");
                default -> throw refused("Reply from SOCKS server contains bad status");
            }
        }

        private static void add(ByteArrayOutputStream message, String text) {
            byte[] bytes = text.getBytes(StandardCharsets.ISO_8859_1);
            message.write(bytes.length);
            message.writeBytes(bytes);
        }

        private void say(byte[] message) throws IOException {
            connection.write(message, 0, message.length);
        }

        private byte[] hear(int count) throws IOException {
            byte[] answer = new byte[count];
            for (int have = 0; have < count; ) {
                int more;
                try {
                    more = connection.read(answer, have, count - have, left(end));
                } catch (SocketTimeoutException e) {
                    throw new SocketTimeoutException("Connect timed out");
                }
                if (more < 0) throw new SocketException("Malformed reply from SOCKS server");
                have += more;
            }
            return answer;
        }

        /** The connection is of no use any more, but the socket is not closed. */
        private SocketException refused(String problem) {
            connection.leave();
            return new SocketException(problem);
        }
    }
}
