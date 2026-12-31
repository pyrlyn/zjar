package com.example;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.SocketException;
import java.net.SocketOption;
import java.net.StandardSocketOptions;
import java.util.Arrays;
import java.util.TreeSet;

/** Every method of a socket for datagrams, in each state it can have. */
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

    private static final InetAddress HERE = InetAddress.getLoopbackAddress();

    private static final class Other extends SocketAddress {}

    private static void packets() {
        byte[] bytes = "0123456789".getBytes();
        DatagramPacket packet = new DatagramPacket(bytes, 4);
        System.out.println(packet.getAddress() + " " + packet.getPort() + " " + packet.getLength() + " " + packet.getOffset() + " " + (packet.getData() == bytes));
        show("no address", packet::getSocketAddress);
        packet.setData(bytes, 2, 5);
        packet.setAddress(HERE);
        packet.setPort(17);
        System.out.println(packet.getSocketAddress() + " " + packet.getOffset() + " " + packet.getLength());
        packet.setSocketAddress(new InetSocketAddress(HERE, 18));
        packet.setLength(3);
        System.out.println(packet.getSocketAddress() + " " + packet.getOffset() + " " + packet.getLength());
        packet.setData(new byte[2]);
        System.out.println(packet.getOffset() + " " + packet.getLength());
        for (int[] pair : new int[][] {{0, 11}, {-1, 2}, {2, -1}, {10, 0}, {11, 0}, {5, 6}, {Integer.MAX_VALUE, 1}}) {
            show(Arrays.toString(pair), () -> new DatagramPacket(bytes, pair[0], pair[1]).getLength());
            show(Arrays.toString(pair), () -> {
                packet.setData(bytes, pair[0], pair[1]);
                return packet.getOffset();
            });
        }
        show("length", () -> {
            packet.setLength(11);
            return "";
        });
        for (int port : new int[] {-1, 0, 65535, 65536}) {
            show("port " + port, () -> {
                packet.setPort(port);
                return packet.getPort();
            });
        }
        show("null", () -> new DatagramPacket(null, 0));
        show("null", () -> {
            packet.setData(null);
            return "";
        });
        show("null address", () -> new DatagramPacket(bytes, 1, null));
        show("other address", () -> new DatagramPacket(bytes, 1, new Other()));
        show("unresolved", () -> new DatagramPacket(bytes, 1, InetSocketAddress.createUnresolved("a", 1)));
        show("with", () -> new DatagramPacket(bytes, 1, 2, HERE, 3).getSocketAddress());
        show("with", () -> new DatagramPacket(bytes, 1, 2, new InetSocketAddress(HERE, 4)).getSocketAddress());
        show("with", () -> new DatagramPacket(bytes, 1, HERE, 5).getSocketAddress());
        show("with", () -> new DatagramPacket(bytes, 1, null, 5).getAddress());
    }

    private static String text(DatagramPacket packet) {
        return new String(packet.getData(), packet.getOffset(), packet.getLength());
    }

    private static DatagramPacket of(String text, SocketAddress to) {
        return new DatagramPacket(text.getBytes(), text.length(), to);
    }

    private static void exchange() throws Exception {
        try (DatagramSocket one = new DatagramSocket(0, HERE); DatagramSocket two = new DatagramSocket(new InetSocketAddress(HERE, 0)); DatagramSocket any = new DatagramSocket()) {
            one.send(of("hello", two.getLocalSocketAddress()));
            DatagramPacket got = new DatagramPacket(new byte[10], 1, 9);
            two.receive(got);
            System.out.println(text(got) + " " + got.getOffset() + " " + got.getSocketAddress().equals(one.getLocalSocketAddress()) + " " + got.getAddress());
            // The room is what it was made with, not what the last one took.
            one.send(of("longer", two.getLocalSocketAddress()));
            two.receive(got);
            System.out.println(text(got));
            one.send(of("0123456789abcdef", two.getLocalSocketAddress()));
            two.receive(got);
            System.out.println(text(got) + " " + got.getLength());
            got.setLength(3);
            one.send(of("0123456789abcdef", two.getLocalSocketAddress()));
            two.receive(got);
            System.out.println(text(got) + " " + got.getLength());
            one.send(of("", two.getLocalSocketAddress()));
            two.receive(got);
            System.out.println(got.getLength());
            got.setData(new byte[0]);
            one.send(of("abc", two.getLocalSocketAddress()));
            two.receive(got);
            System.out.println(got.getLength() + " " + got.getPort() / got.getPort());

            // One without an address of its own has it from the system.
            System.out.println(any.getLocalAddress() + " " + (any.getLocalPort() > 0) + " " + any.isBound());
            any.send(of("from any", two.getLocalSocketAddress()));
            got.setData(new byte[20]);
            two.receive(got);
            System.out.println(text(got) + " " + (got.getPort() == any.getLocalPort()) + " " + got.getAddress());
            two.send(of("back", got.getSocketAddress()));
            any.receive(got);
            System.out.println(text(got) + " " + got.getSocketAddress().equals(two.getLocalSocketAddress()));

            for (int size : new int[] {9216, 9217, 65507, 65508, 100_000}) {
                show("size " + size, () -> {
                    one.send(new DatagramPacket(new byte[size], size, two.getLocalSocketAddress()));
                    return "sent";
                });
            }
            two.setReceiveBufferSize(200_000);
            one.setSendBufferSize(65507);
            byte[] large = new byte[65507];
            for (int i = 0; i < large.length; i++) large[i] = (byte) (i * 31 >> 3);
            two.setSoTimeout(2000);
            while (two.getReceiveBufferSize() > 0) {
                one.send(new DatagramPacket(large, large.length, two.getLocalSocketAddress()));
                DatagramPacket all = new DatagramPacket(new byte[70_000], 70_000);
                two.receive(all);
                // First come the empty ones from above.
                if (all.getLength() != 65507 || all.getData()[100] == 0) continue;
                System.out.println(all.getLength() + " " + Arrays.equals(large, Arrays.copyOf(all.getData(), all.getLength())));
                break;
            }
            any.connect(two.getLocalSocketAddress());
            System.out.println(any.getLocalAddress());
            any.disconnect();
            System.out.println(any.getLocalAddress() + " " + (any.getLocalPort() > 0));
            two.setSoTimeout(20);
            show("late", () -> {
                two.receive(got);
                return "";
            });
            show("no address", () -> {
                one.send(new DatagramPacket(new byte[1], 1));
                return "";
            });
            show("port 0", () -> {
                one.send(new DatagramPacket(new byte[1], 1, HERE, 0));
                return "";
            });
            show("null", () -> {
                one.send(null);
                return "";
            });
            show("null", () -> {
                one.receive(null);
                return "";
            });
        }
    }

    private static void connected() throws Exception {
        try (DatagramSocket one = new DatagramSocket(0, HERE); DatagramSocket two = new DatagramSocket(0, HERE); DatagramSocket three = new DatagramSocket(0, HERE)) {
            state("before", one, two);
            // What came from another one before is gone.
            three.send(of("early", one.getLocalSocketAddress()));
            one.connect(two.getLocalSocketAddress());
            state("connected", one, two);
            three.send(of("other", one.getLocalSocketAddress()));
            two.send(of("mine", one.getLocalSocketAddress()));
            DatagramPacket got = new DatagramPacket(new byte[10], 10);
            one.setSoTimeout(1000);
            one.receive(got);
            System.out.println(text(got) + " " + got.getSocketAddress().equals(two.getLocalSocketAddress()));
            // Without an address it goes to the other side, and says so.
            DatagramPacket sent = new DatagramPacket("plain".getBytes(), 5);
            one.send(sent);
            two.receive(got);
            System.out.println(text(got) + " " + sent.getSocketAddress().equals(two.getLocalSocketAddress()));
            show("elsewhere", () -> {
                one.send(of("x", three.getLocalSocketAddress()));
                return "sent";
            });
            one.connect(three.getLocalSocketAddress());
            System.out.println("again: " + one.getRemoteSocketAddress().equals(three.getLocalSocketAddress()));
            one.disconnect();
            state("disconnected", one, two);
            one.disconnect();
            three.send(of("later", one.getLocalSocketAddress()));
            one.receive(got);
            System.out.println(text(got));
            show("port 0", () -> {
                one.connect(HERE, 0);
                return one.isConnected();
            });
            show("port -1", () -> {
                one.connect(HERE, -1);
                return "";
            });
            show("null", () -> {
                one.connect(null, 1);
                return "";
            });
            show("null", () -> {
                one.connect(null);
                return "";
            });
            show("other", () -> {
                one.connect(new Other());
                return "";
            });
            show("unresolved", () -> {
                one.connect(InetSocketAddress.createUnresolved("nowhere", 1));
                return "";
            });
        }
        // Nobody is there, which the system says with the next call.
        int free;
        try (DatagramSocket gone = new DatagramSocket(0, HERE)) {
            free = gone.getLocalPort();
        }
        try (DatagramSocket one = new DatagramSocket()) {
            one.connect(HERE, free);
            one.setSoTimeout(1000);
            one.send(new DatagramPacket(new byte[1], 1));
            show("nobody", () -> {
                one.receive(new DatagramPacket(new byte[1], 1));
                return "";
            });
            System.out.println(one.getLocalAddress());
            one.close();
            state("closed", one, one);
        }
    }

    private static void state(String what, DatagramSocket socket, DatagramSocket other) {
        SocketAddress own = socket.getLocalSocketAddress(), to = socket.getRemoteSocketAddress();
        System.out.println(what + ": " + socket.isBound() + " " + socket.isConnected() + " " + socket.isClosed() + " " + socket.getInetAddress() + " " + (socket.getPort() == other.getLocalPort() ? "its port" : socket.getPort() > 0 ? "another port" : socket.getPort() + "") + " " + (to == null ? null : to.equals(other.getLocalSocketAddress())) + " " + socket.getLocalAddress() + " " + (socket.getLocalPort() > 0 ? "a port" : socket.getLocalPort() + "") + " " + (own == null ? null : ((InetSocketAddress) own).getAddress()));
    }

    private static void binding() throws Exception {
        DatagramSocket socket = new DatagramSocket(null);
        state("unbound", socket, new DatagramSocket(null));
        show("other", () -> {
            socket.bind(new Other());
            return "";
        });
        show("unresolved", () -> {
            socket.bind(InetSocketAddress.createUnresolved("nowhere", 0));
            return "";
        });
        show("not here", () -> {
            socket.bind(new InetSocketAddress("192.0.2.1", 0));
            return "";
        });
        socket.bind(null);
        state("bound", socket, new DatagramSocket(null));
        show("again", () -> {
            socket.bind(null);
            return "";
        });
        show("used", () -> new DatagramSocket(socket.getLocalPort()));
        show("used", () -> new DatagramSocket(socket.getLocalPort(), HERE).isBound());
        show("port", () -> new DatagramSocket(70_000));
        show("port", () -> new DatagramSocket(-1));
        socket.close();
        socket.close();
        // The first use gives it a port.
        try (DatagramSocket lazy = new DatagramSocket(null); DatagramSocket to = new DatagramSocket(0, HERE)) {
            lazy.send(of("x", to.getLocalSocketAddress()));
            state("sent", lazy, to);
        }
        try (DatagramSocket lazy = new DatagramSocket(null); DatagramSocket to = new DatagramSocket(0, HERE)) {
            lazy.connect(to.getLocalSocketAddress());
            state("connected", lazy, to);
        }
        try (DatagramSocket lazy = new DatagramSocket(null)) {
            lazy.setSoTimeout(5);
            show("receives", () -> {
                lazy.receive(new DatagramPacket(new byte[1], 1));
                return "";
            });
            state("received", lazy, lazy);
        }
    }

    @SuppressWarnings("unchecked")
    private static void options() throws Exception {
        DatagramSocket socket = new DatagramSocket(0, HERE);
        System.out.println(socket.getSoTimeout() + " " + socket.getReuseAddress() + " " + socket.getBroadcast() + " " + socket.getTrafficClass() + " " + socket.getSendBufferSize() + " " + socket.getReceiveBufferSize());
        socket.setSoTimeout(7);
        socket.setReuseAddress(true);
        socket.setBroadcast(false);
        socket.setTrafficClass(8);
        socket.setSendBufferSize(5000);
        socket.setReceiveBufferSize(6000);
        System.out.println(socket.getSoTimeout() + " " + socket.getReuseAddress() + " " + socket.getBroadcast() + " " + socket.getTrafficClass() + " " + socket.getSendBufferSize() + " " + socket.getReceiveBufferSize());
        TreeSet<String> names = new TreeSet<>();
        for (SocketOption<?> option : socket.supportedOptions()) names.add(option.name());
        System.out.println(names);
        for (SocketOption<?> option : new SocketOption<?>[] {StandardSocketOptions.SO_SNDBUF, StandardSocketOptions.SO_RCVBUF, StandardSocketOptions.SO_REUSEADDR, StandardSocketOptions.SO_REUSEPORT, StandardSocketOptions.SO_BROADCAST, StandardSocketOptions.IP_TOS, StandardSocketOptions.IP_MULTICAST_TTL, StandardSocketOptions.IP_MULTICAST_LOOP, StandardSocketOptions.IP_MULTICAST_IF, StandardSocketOptions.TCP_NODELAY, StandardSocketOptions.SO_LINGER, null}) {
            show("get " + option, () -> socket.getOption(option));
            show("null " + option, () -> socket.setOption(option, null) == socket);
            for (Object value : new Object[] {true, 3, -1, 256, "text"}) {
                show(value + " " + option, () -> {
                    socket.setOption((SocketOption<Object>) option, value);
                    return socket.getOption(option);
                });
            }
        }
        Work[] wrong = {
            () -> {
                socket.setSoTimeout(-1);
                return "";
            }, () -> {
                socket.setSendBufferSize(0);
                return "";
            }, () -> {
                socket.setReceiveBufferSize(-5);
                return "";
            }, () -> {
                socket.setTrafficClass(256);
                return "";
            }, () -> {
                socket.setTrafficClass(-1);
                return "";
            },
        };
        for (Work work : wrong) show("wrong", work);
        socket.close();
        for (Work work : wrong) show("closed", work);
        Work[] calls = {
            socket::getSoTimeout, socket::getSendBufferSize, socket::getReceiveBufferSize, socket::getReuseAddress, socket::getBroadcast, socket::getTrafficClass,
            () -> socket.getOption(StandardSocketOptions.SO_SNDBUF), () -> socket.setOption(StandardSocketOptions.SO_SNDBUF, 1), () -> socket.getOption(StandardSocketOptions.SO_LINGER), () -> socket.supportedOptions().size() > 5,
            () -> {
                socket.setBroadcast(true);
                return "";
            }, () -> {
                socket.bind(null);
                return "";
            }, () -> {
                socket.connect(HERE, 5);
                return socket.isConnected();
            }, () -> {
                socket.connect(new InetSocketAddress(HERE, 5));
                return "";
            }, () -> {
                socket.disconnect();
                return "";
            }, () -> {
                socket.send(new DatagramPacket(new byte[1], 1, HERE, 5));
                return "";
            }, () -> {
                socket.receive(new DatagramPacket(new byte[1], 1));
                return "";
            },
        };
        for (int i = 0; i < calls.length; i++) show("closed " + i, calls[i]);
    }

    /** Another thread closes it, or sends what this one waits for. */
    private static void threads() throws Exception {
        DatagramSocket socket = new DatagramSocket(0, HERE);
        Thread closes = new Thread(() -> {
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                System.out.println(e);
            }
            socket.close();
        });
        closes.start();
        show("closed by another", () -> {
            socket.receive(new DatagramPacket(new byte[1], 1));
            return "";
        });
        closes.join();
        try (DatagramSocket server = new DatagramSocket(0, HERE)) {
            Thread echo = new Thread(() -> {
                try {
                    DatagramPacket packet = new DatagramPacket(new byte[100], 100);
                    do {
                        packet.setLength(100);
                        server.receive(packet);
                        server.send(packet);
                    } while (packet.getLength() > 0);
                } catch (IOException e) {
                    System.out.println(e);
                }
            });
            echo.start();
            int[] sums = new int[4];
            Thread[] clients = new Thread[4];
            for (int i = 0; i < clients.length; i++) {
                int number = i;
                clients[i] = new Thread(() -> {
                    try (DatagramSocket client = new DatagramSocket()) {
                        client.connect(server.getLocalSocketAddress());
                        client.setSoTimeout(5000);
                        DatagramPacket back = new DatagramPacket(new byte[20], 20);
                        for (int j = 0; j < 100; j++) {
                            byte[] bytes = ("" + (number * 1000 + j)).getBytes();
                            client.send(new DatagramPacket(bytes, bytes.length));
                            client.receive(back);
                            sums[number] += Integer.parseInt(text(back));
                        }
                    } catch (IOException e) {
                        System.out.println(e);
                    }
                });
                clients[i].start();
            }
            for (Thread client : clients) client.join();
            System.out.println(Arrays.toString(sums));
            try (DatagramSocket last = new DatagramSocket()) {
                last.send(new DatagramPacket(new byte[0], 0, server.getLocalSocketAddress()));
            }
            echo.join();
        }
    }

    public static void main(String[] args) throws Exception {
        packets();
        exchange();
        connected();
        binding();
        options();
        threads();
        try (DatagramSocket six = new DatagramSocket(0, InetAddress.getByName("::1")); DatagramSocket four = new DatagramSocket()) {
            four.send(of("to six", six.getLocalSocketAddress()));
            DatagramPacket got = new DatagramPacket(new byte[10], 10);
            six.receive(got);
            System.out.println(text(got) + " " + got.getAddress() + " " + six.getLocalAddress());
        } catch (SocketException e) {
            System.out.println(e);
        }
    }
}
