package com.example;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.NetworkInterface;
import java.net.SocketAddress;
import java.net.StandardSocketOptions;
import java.util.Arrays;

/** Groups that a socket joins, on the interface of this computer alone. */
public final class Main {
    private interface Work {
        Object run() throws Exception;
    }

    private static void show(String what, Work work) {
        try {
            System.out.println(what + ": " + work.run());
        } catch (Exception e) {
            System.out.println(what + ": " + e + (e.getCause() == null ? "" : " because of " + e.getCause()));
        }
    }

    private static final class Other extends SocketAddress {}

    private static String receive(DatagramSocket socket) throws Exception {
        DatagramPacket packet = new DatagramPacket(new byte[20], 20);
        socket.receive(packet);
        return new String(packet.getData(), 0, packet.getLength()) + " " + packet.getAddress();
    }

    @SuppressWarnings("deprecation")
    private static void groups(NetworkInterface loop) throws Exception {
        InetAddress group = InetAddress.getByName("ff11::1:3");
        try (MulticastSocket socket = new MulticastSocket(0); MulticastSocket sender = new MulticastSocket()) {
            System.out.println(socket.getReuseAddress() + " " + socket.getTimeToLive() + " " + socket.getTTL() + " " + socket.getLoopbackMode() + " " + socket.getInterface() + " " + socket.getNetworkInterface().getName() + " " + socket.getNetworkInterface().getIndex() + " " + socket.getNetworkInterface().getDisplayName());
            socket.setSoTimeout(300);
            sender.setNetworkInterface(loop);
            System.out.println(sender.getNetworkInterface().getName() + " " + sender.getInterface());
            InetSocketAddress place = new InetSocketAddress(group, 0);
            socket.joinGroup(place, loop);
            DatagramPacket packet = new DatagramPacket("to all".getBytes(), 6, group, socket.getLocalPort());
            sender.send(packet);
            show("joined", () -> receive(socket));
            sender.send(packet, (byte) 5);
            show("with a time", () -> receive(socket));
            System.out.println(sender.getTimeToLive());
            show("again", () -> {
                socket.joinGroup(place, loop);
                return "";
            });
            socket.leaveGroup(place, loop);
            sender.send(packet);
            show("left", () -> receive(socket));
            show("again", () -> {
                socket.leaveGroup(place, loop);
                return "";
            });
            // The system joins on its own.
            socket.setNetworkInterface(loop);
            socket.joinGroup(group);
            sender.send(packet);
            show("joined", () -> receive(socket));
            socket.leaveGroup(group);
            InetSocketAddress four = new InetSocketAddress("239.1.2.3", 0);
            socket.joinGroup(four, loop);
            socket.leaveGroup(four, loop);
            show("not joined", () -> {
                socket.leaveGroup(four, loop);
                return "";
            });
            // It stays in a group, and keeps its options, when it is connected for a while.
            socket.joinGroup(place, loop);
            socket.setTimeToLive(9);
            socket.connect(InetAddress.getByName("::1"), 9);
            socket.disconnect();
            sender.send(packet);
            show("still joined", () -> receive(socket) + " " + socket.getTimeToLive() + " " + socket.getReuseAddress());
            socket.leaveGroup(place, loop);
            sender.setLoopbackMode(true);
            System.out.println(sender.getLoopbackMode() + " " + sender.getOption(StandardSocketOptions.IP_MULTICAST_LOOP));
            sender.setTimeToLive(200);
            System.out.println(sender.getTTL() + " " + sender.getTimeToLive());
            sender.setTTL((byte) -3);
            System.out.println(sender.getTTL() + " " + sender.getTimeToLive() + " " + sender.getOption(StandardSocketOptions.IP_MULTICAST_TTL));
            System.out.println(sender.setOption(StandardSocketOptions.IP_MULTICAST_IF, loop).getOption(StandardSocketOptions.IP_MULTICAST_IF).getName());
            sender.setInterface(InetAddress.getLoopbackAddress());
            System.out.println(sender.getInterface() + " " + sender.getNetworkInterface().getName());

            show("time", () -> {
                sender.setTimeToLive(256);
                return "";
            });
            show("time", () -> {
                sender.setTimeToLive(-1);
                return "";
            });
            show("no group", () -> {
                socket.joinGroup(InetAddress.getLoopbackAddress());
                return "";
            });
            show("no group", () -> {
                socket.joinGroup(new InetSocketAddress("127.0.0.1", 0), loop);
                return "";
            });
            show("no group", () -> {
                socket.leaveGroup(InetAddress.getLoopbackAddress());
                return "";
            });
            show("other", () -> {
                socket.joinGroup(new Other(), loop);
                return "";
            });
            show("null", () -> {
                socket.joinGroup(null, loop);
                return "";
            });
            show("null", () -> {
                socket.joinGroup((InetAddress) null);
                return "";
            });
            show("null", () -> {
                socket.leaveGroup(null, loop);
                return "";
            });
            show("null", () -> {
                socket.setNetworkInterface(null);
                return "";
            });
            show("null", () -> {
                socket.setInterface(null);
                return "";
            });
            show("not here", () -> {
                socket.setInterface(InetAddress.getByName("192.0.2.1"));
                return "";
            });
            socket.close();
            Work[] calls = {
                socket::getTimeToLive, socket::getTTL, socket::getLoopbackMode, socket::getInterface, socket::getNetworkInterface,
                () -> {
                    socket.setTimeToLive(3);
                    return "";
                }, () -> {
                    socket.setTimeToLive(-3);
                    return "";
                }, () -> {
                    socket.setLoopbackMode(true);
                    return "";
                }, () -> {
                    socket.joinGroup(group);
                    return "";
                }, () -> {
                    socket.joinGroup(place, loop);
                    return "";
                }, () -> {
                    socket.leaveGroup(place, loop);
                    return "";
                }, () -> {
                    socket.setNetworkInterface(loop);
                    return "";
                }, () -> {
                    socket.setInterface(InetAddress.getLoopbackAddress());
                    return "";
                }, () -> {
                    socket.send(packet, (byte) 1);
                    return "";
                },
            };
            for (int i = 0; i < calls.length; i++) show("closed " + i, calls[i]);
        }
    }

    public static void main(String[] args) throws Exception {
        NetworkInterface loop = NetworkInterface.getByInetAddress(InetAddress.getLoopbackAddress());
        groups(loop);
        // Two of them can have the same port.
        try (MulticastSocket one = new MulticastSocket(0); MulticastSocket two = new MulticastSocket(new InetSocketAddress(one.getLocalPort())); MulticastSocket none = new MulticastSocket(null)) {
            System.out.println((one.getLocalPort() == two.getLocalPort()) + " " + none.isBound() + " " + none.getReuseAddress());
            InetSocketAddress group = new InetSocketAddress(InetAddress.getByName("ff11::1:4"), 0);
            for (MulticastSocket socket : Arrays.asList(one, two)) {
                socket.setSoTimeout(1000);
                socket.joinGroup(group, loop);
            }
            try (DatagramSocket sender = new DatagramSocket()) {
                sender.setOption(StandardSocketOptions.IP_MULTICAST_IF, loop);
                sender.send(new DatagramPacket("both".getBytes(), 4, group.getAddress(), one.getLocalPort()));
            }
            System.out.println(receive(one) + " " + receive(two));
        }
        try (DatagramSocket socket = new DatagramSocket(null)) {
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(0));
            socket.setSoTimeout(1000);
            InetSocketAddress group = new InetSocketAddress(InetAddress.getByName("ff11::1:2"), 0);
            socket.joinGroup(group, loop);
            try (DatagramSocket sender = new DatagramSocket()) {
                sender.setOption(StandardSocketOptions.IP_MULTICAST_IF, loop);
                sender.send(new DatagramPacket("six".getBytes(), 3, group.getAddress(), socket.getLocalPort()));
            }
            DatagramPacket packet = new DatagramPacket(new byte[20], 20);
            show("six", () -> {
                socket.receive(packet);
                return packet.getLength();
            });
            socket.leaveGroup(group, loop);
        }
    }
}
