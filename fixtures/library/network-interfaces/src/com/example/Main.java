package com.example;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/** The network interfaces of the computer, as Java names and describes them. */
public final class Main {
    private interface Work {
        Object run() throws Exception;
    }

    private static void show(String what, Work work) {
        try {
            System.out.println(what + ": " + work.run());
        } catch (Exception e) {
            System.out.println(what + ": " + e);
        }
    }

    private static String numbers(byte[] bytes) {
        if (bytes == null) return "none";
        StringBuilder text = new StringBuilder();
        for (byte one : bytes) text.append(String.format("%02x", one));
        return text.toString();
    }

    private static void describe(NetworkInterface one) throws Exception {
        System.out.println(one + " " + one.getName() + " " + one.getDisplayName() + " " + one.getIndex() + " " + one.isUp() + " " + one.isLoopback() + " " + one.isPointToPoint() + " " + one.supportsMulticast() + " " + one.isVirtual() + " " + one.getMTU() + " " + numbers(one.getHardwareAddress()) + " " + one.getParent() + " " + Collections.list(one.getSubInterfaces()) + " " + one.subInterfaces().count());
        System.out.println("  " + Collections.list(one.getInetAddresses()) + " " + one.inetAddresses().count());
        for (InterfaceAddress address : one.getInterfaceAddresses()) {
            System.out.println("  " + address + " " + address.getAddress() + " " + address.getBroadcast() + " " + address.getNetworkPrefixLength() + " " + address.equals(address) + " " + (address.hashCode() == address.getAddress().hashCode() + (address.getBroadcast() == null ? 0 : address.getBroadcast().hashCode()) + address.getNetworkPrefixLength()));
            NetworkInterface found = NetworkInterface.getByInetAddress(address.getAddress());
            System.out.println("  " + (found == null ? null : found.getName()));
        }
        NetworkInterface same = NetworkInterface.getByName(one.getName());
        System.out.println("  " + one.equals(same) + " " + (one.hashCode() == same.hashCode()) + " " + (one.hashCode() == one.getName().hashCode()) + " " + NetworkInterface.getByIndex(one.getIndex()));
    }

    /** Those of the computer can change between two runs, so this only says what is wrong. */
    private static void check(NetworkInterface one) throws Exception {
        List<InetAddress> addresses = Collections.list(one.getInetAddresses());
        List<InetAddress> same = new ArrayList<>();
        for (InterfaceAddress address : one.getInterfaceAddresses()) {
            same.add(address.getAddress());
            int bits = address.getAddress().getAddress().length * 8;
            if (address.getNetworkPrefixLength() < 0 || address.getNetworkPrefixLength() > bits) System.out.println("prefix " + address);
            if (address.getAddress() instanceof Inet6Address six && (six.getScopeId() != one.getIndex() || !six.getHostAddress().endsWith("%" + one.getName()))) System.out.println("scope " + six);
        }
        if (!addresses.equals(same) || addresses.isEmpty()) System.out.println("addresses " + one);
        if (!one.toString().equals("name:" + one.getName() + " (" + one.getDisplayName() + ")")) System.out.println("text " + one);
        if (one.getIndex() <= 0 || one.isVirtual() || one.getParent() != null) System.out.println("kind " + one);
    }

    public static void main(String[] args) throws Exception {
        List<NetworkInterface> all = Collections.list(NetworkInterface.getNetworkInterfaces());
        System.out.println(NetworkInterface.networkInterfaces().collect(Collectors.toList()).containsAll(List.of(all.get(all.size() - 1))));
        System.out.println(all.get(all.size() - 1));
        for (NetworkInterface one : all) check(one);
        describe(NetworkInterface.getByInetAddress(InetAddress.getLoopbackAddress()));

        show("name", () -> NetworkInterface.getByName("none0"));
        show("name", () -> NetworkInterface.getByName(""));
        show("name", () -> NetworkInterface.getByName(null));
        show("index", () -> NetworkInterface.getByIndex(-1));
        show("index", () -> NetworkInterface.getByIndex(0));
        show("index", () -> NetworkInterface.getByIndex(100_000));
        show("address", () -> NetworkInterface.getByInetAddress(null));
        show("address", () -> NetworkInterface.getByInetAddress(InetAddress.getByName("192.0.2.7")));
        show("address", () -> NetworkInterface.getByInetAddress(InetAddress.getByName("0.0.0.0")));
        show("scope", () -> NetworkInterface.getByInetAddress(InetAddress.getByName("fe80::1%1")).getName());
        show("scope", () -> NetworkInterface.getByInetAddress(InetAddress.getByName("::1")).getName());
        show("other scope", () -> NetworkInterface.getByInetAddress(InetAddress.getByName("::1%9999")));

        NetworkInterface loop = NetworkInterface.getByInetAddress(InetAddress.getLoopbackAddress());
        System.out.println(loop.equals(null) + " " + loop.equals("lo0") + " " + loop.isLoopback());
        // An address of IPv6 can say to which one it belongs.
        byte[] link = new byte[16];
        link[0] = (byte) 0xFE;
        link[1] = (byte) 0x80;
        link[15] = 1;
        show("with", () -> {
            Inet6Address with = Inet6Address.getByAddress("here", link, loop);
            return with + " " + with.getScopedInterface() + " " + with.getScopeId();
        });
        show("with", () -> Inet6Address.getByAddress(null, link, (NetworkInterface) null).getScopedInterface());
        show("with", () -> Inet6Address.getByAddress(null, new byte[4], loop));
        show("with", () -> Inet6Address.getByAddress(null, link, 3).getScopedInterface());
        show("here", () -> InetAddress.getLoopbackAddress().isReachable(1000));
        show("here", () -> InetAddress.getByName("::1").isReachable(1000));
        show("here", () -> InetAddress.getLoopbackAddress().isReachable(loop, 5, 1000));
        show("time", () -> InetAddress.getLoopbackAddress().isReachable(-1));
        show("hops", () -> InetAddress.getLoopbackAddress().isReachable(loop, -1, 1));
        for (InetAddress address : new InetAddress[] {InetAddress.getByName("127.0.0.1"), InetAddress.getByName("::1")}) System.out.println(address instanceof Inet4Address);
    }
}
