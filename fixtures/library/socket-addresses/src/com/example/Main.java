package com.example;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.BindException;
import java.net.ConnectException;
import java.net.HttpRetryException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NoRouteToHostException;
import java.net.PortUnreachableException;
import java.net.Proxy;
import java.net.SocketAddress;
import java.net.SocketException;
import java.net.SocketOption;
import java.net.SocketTimeoutException;
import java.net.StandardSocketOptions;

/** Addresses with ports, proxies, options and exceptions, without a connection. */
public class Main {
    private interface Call {
        Object run() throws Exception;
    }

    private static void show(String what, Call call) {
        try {
            System.out.println(what + ": " + call.run());
        } catch (Exception e) {
            System.out.println(what + " throws " + e);
        }
    }

    private static final class Other extends SocketAddress {
        public String toString() {
            return "other";
        }
    }

    private static void one(InetSocketAddress address) {
        System.out.println(address + " " + address.getPort() + " " + address.getAddress() + " " + address.getHostString() + " " + address.isUnresolved() + " " + address.hashCode());
    }

    public static void main(String[] args) throws Exception {
        InetAddress four = InetAddress.getByAddress(new byte[] {10, 1, 2, 3});
        InetAddress named = InetAddress.getByAddress("Named", new byte[] {10, 1, 2, 3});
        InetAddress six = InetAddress.getByName("::1");
        InetSocketAddress[] all = {
            new InetSocketAddress(0), new InetSocketAddress(80), new InetSocketAddress(four, 80), new InetSocketAddress(named, 80), new InetSocketAddress(six, 65535), new InetSocketAddress((InetAddress) null, 80),
            new InetSocketAddress("10.1.2.3", 80), new InetSocketAddress("::1", 65535), new InetSocketAddress("2001:db8::1%5", 7), InetSocketAddress.createUnresolved("Named", 80), InetSocketAddress.createUnresolved("named", 80), InetSocketAddress.createUnresolved("named", 81),
            InetSocketAddress.createUnresolved("", 0), InetSocketAddress.createUnresolved("10.1.2.3", 80), InetSocketAddress.createUnresolved("::1", 80), new InetSocketAddress("no.such.host.invalid", 9),
        };
        for (InetSocketAddress address : all) {
            one(address);
            StringBuilder line = new StringBuilder();
            for (InetSocketAddress other : all) line.append(address.equals(other) ? '=' : '.');
            System.out.println(line);
        }
        System.out.println(all[8].getHostName() + " " + all[9].getHostName() + " " + all[3].getHostName() + " " + all[0].equals(null) + " " + all[0].equals("x"));
        for (int port : new int[] {-1, 65536, Integer.MIN_VALUE}) {
            show("port " + port, () -> new InetSocketAddress(port));
            show("port " + port, () -> new InetSocketAddress("10.1.2.3", port));
            show("port " + port, () -> InetSocketAddress.createUnresolved("x", port));
        }
        show("no name", () -> new InetSocketAddress((String) null, 1));
        show("no name", () -> InetSocketAddress.createUnresolved(null, 1));
        show("neither", () -> InetSocketAddress.createUnresolved(null, -1));

        System.out.println(Proxy.NO_PROXY + " " + Proxy.NO_PROXY.type() + " " + Proxy.NO_PROXY.address() + " " + Proxy.NO_PROXY.equals(Proxy.NO_PROXY));
        Proxy[] proxies = {new Proxy(Proxy.Type.HTTP, all[2]), new Proxy(Proxy.Type.SOCKS, all[2]), new Proxy(Proxy.Type.HTTP, all[3]), new Proxy(Proxy.Type.HTTP, all[9]), Proxy.NO_PROXY};
        for (Proxy proxy : proxies) {
            StringBuilder line = new StringBuilder();
            for (Proxy other : proxies) line.append(proxy.equals(other) ? '=' : '.');
            System.out.println(proxy + " " + line + " " + (proxy.address() == null ? 0 : proxy.address().hashCode()) + " " + proxy.equals("x"));
        }
        System.out.println(proxies[0].hashCode() == proxies[2].hashCode());
        show("direct", () -> new Proxy(Proxy.Type.DIRECT, all[2]));
        show("no address", () -> new Proxy(Proxy.Type.HTTP, null));
        show("other", () -> new Proxy(Proxy.Type.HTTP, new Other()));
        show("no type", () -> new Proxy(null, all[2]));
        for (Proxy.Type type : Proxy.Type.values()) System.out.println(type + " " + type.ordinal());

        for (SocketOption<?> option : new SocketOption<?>[] {StandardSocketOptions.SO_BROADCAST, StandardSocketOptions.SO_KEEPALIVE, StandardSocketOptions.SO_SNDBUF, StandardSocketOptions.SO_RCVBUF, StandardSocketOptions.SO_REUSEADDR, StandardSocketOptions.SO_REUSEPORT, StandardSocketOptions.SO_LINGER, StandardSocketOptions.IP_TOS, StandardSocketOptions.IP_MULTICAST_TTL, StandardSocketOptions.IP_MULTICAST_LOOP, StandardSocketOptions.TCP_NODELAY})
            System.out.println(option + " " + option.name() + " " + option.type());

        for (IOException e : new IOException[] {new SocketException(), new SocketException("a"), new ConnectException(), new ConnectException("a"), new BindException(), new BindException("a"), new NoRouteToHostException(), new NoRouteToHostException("a"), new PortUnreachableException(), new PortUnreachableException("a"), new SocketTimeoutException(), new SocketTimeoutException("a"), new HttpRetryException("a", 5), new HttpRetryException("a", 5, "b")})
            System.out.println(e + " " + (e instanceof SocketException) + " " + (e instanceof InterruptedIOException ? ((InterruptedIOException) e).bytesTransferred : -1));
        HttpRetryException retry = new HttpRetryException("a", 5, "b");
        System.out.println(retry.responseCode() + retry.getReason() + retry.getLocation() + new HttpRetryException(null, 1).getLocation());
    }
}
