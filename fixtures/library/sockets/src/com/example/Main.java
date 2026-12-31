package com.example;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketException;
import java.net.SocketOption;
import java.net.StandardSocketOptions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;

/** Connections of the program with itself. */
public class Main {
    private interface Call {
        Object run() throws Exception;
    }

    private interface Step {
        void run() throws Exception;
    }

    private static final List<Integer> ports = new ArrayList<>();
    private static final InetAddress HERE = InetAddress.getLoopbackAddress();

    /** The ports that the system chose have other names each time. */
    private static int note(int port) {
        if (port > 0 && !ports.contains(port)) ports.add(port);
        return port;
    }

    private static String plain(Object value) {
        String text = String.valueOf(value);
        for (int i = 0; i < ports.size(); i++) text = text.replaceAll("\\b" + ports.get(i) + "\\b", "P");
        return text;
    }

    private static void show(String what, Call call) {
        try {
            System.out.println("  " + what + ": " + plain(call.run()));
        } catch (Exception e) {
            System.out.println("  " + what + " throws " + plain(e) + (e.getCause() == null ? "" : " by " + plain(e.getCause())));
        }
    }

    private static void run(String what, Step step) {
        show(what, () -> {
            step.run();
            return "done";
        });
    }

    private static void state(String what, Socket socket) {
        note(socket.getLocalPort());
        note(socket.getPort());
        System.out.println(what + " " + plain(socket) + " " + socket.isConnected() + " " + socket.isBound() + " " + socket.isClosed() + " " + socket.isInputShutdown() + " " + socket.isOutputShutdown());
        System.out.println(plain("  " + socket.getInetAddress() + " " + socket.getPort() + " " + socket.getLocalAddress() + " " + socket.getLocalPort() + " " + socket.getRemoteSocketAddress() + " " + socket.getLocalSocketAddress()));
    }

    private static void state(String what, ServerSocket server) {
        note(server.getLocalPort());
        System.out.println(what + " " + plain(server) + " " + server.isBound() + " " + server.isClosed() + " " + plain(server.getInetAddress() + " " + server.getLocalPort() + " " + server.getLocalSocketAddress()));
    }

    private static void options(Socket socket) {
        show("delay", () -> socket.getTcpNoDelay());
        run("set delay", () -> socket.setTcpNoDelay(true));
        show("delay", () -> socket.getTcpNoDelay());
        show("linger", () -> socket.getSoLinger());
        run("set linger", () -> socket.setSoLinger(true, 7));
        show("linger", () -> socket.getSoLinger());
        run("set linger", () -> socket.setSoLinger(true, 70000));
        show("linger", () -> socket.getSoLinger());
        run("set linger", () -> socket.setSoLinger(true, -1));
        run("set linger", () -> socket.setSoLinger(false, -1));
        show("linger", () -> socket.getSoLinger());
        show("urgent", () -> socket.getOOBInline());
        run("set urgent", () -> socket.setOOBInline(true));
        show("urgent", () -> socket.getOOBInline());
        show("timeout", () -> socket.getSoTimeout());
        run("set timeout", () -> socket.setSoTimeout(1234));
        show("timeout", () -> socket.getSoTimeout());
        run("set timeout", () -> socket.setSoTimeout(-1));
        run("set timeout", () -> socket.setSoTimeout(0));
        run("set send", () -> socket.setSendBufferSize(40000));
        show("send", () -> socket.getSendBufferSize() >= 40000);
        run("set send", () -> socket.setSendBufferSize(0));
        run("set receive", () -> socket.setReceiveBufferSize(50000));
        show("receive", () -> socket.getReceiveBufferSize() >= 50000);
        run("set receive", () -> socket.setReceiveBufferSize(-1));
        show("alive", () -> socket.getKeepAlive());
        run("set alive", () -> socket.setKeepAlive(true));
        show("alive", () -> socket.getKeepAlive());
        show("class", () -> socket.getTrafficClass());
        run("set class", () -> socket.setTrafficClass(16));
        show("class", () -> socket.getTrafficClass());
        run("set class", () -> socket.setTrafficClass(256));
        show("reuse", () -> socket.getReuseAddress());
        run("set reuse", () -> socket.setReuseAddress(true));
        show("reuse", () -> socket.getReuseAddress());
        run("set reuse", () -> socket.setReuseAddress(false));
        run("preferences", () -> socket.setPerformancePreferences(1, 2, 3));
        for (SocketOption<Boolean> option : List.of(StandardSocketOptions.SO_KEEPALIVE, StandardSocketOptions.SO_REUSEADDR, StandardSocketOptions.SO_REUSEPORT, StandardSocketOptions.TCP_NODELAY, StandardSocketOptions.SO_BROADCAST)) {
            show("option " + option, () -> socket.getOption(option));
            show("set " + option, () -> socket.setOption(option, true) == socket);
            show("option " + option, () -> socket.getOption(option));
            show("set " + option, () -> socket.setOption(option, null) == socket);
        }
        for (SocketOption<Integer> option : List.of(StandardSocketOptions.SO_SNDBUF, StandardSocketOptions.SO_RCVBUF, StandardSocketOptions.SO_LINGER, StandardSocketOptions.IP_TOS)) {
            show("set " + option, () -> socket.setOption(option, 30000) == socket);
            show("option " + option, () -> socket.getOption(option) >= 30000 ? "large" : socket.getOption(option));
            show("set " + option, () -> socket.setOption(option, -5) == socket);
        }
        show("no option", () -> socket.getOption(null));
        show("no option", () -> socket.setOption(null, 1));
        TreeSet<String> names = new TreeSet<>();
        for (SocketOption<?> option : socket.supportedOptions()) if (option.name().startsWith("SO_") && !option.name().contains("INCOMING")) names.add(option.name());
        System.out.println("  " + names);
    }

    private static void unconnected() throws IOException {
        Socket socket = new Socket();
        state("new", socket);
        show("in", () -> socket.getInputStream());
        show("out", () -> socket.getOutputStream());
        run("shut in", () -> socket.shutdownInput());
        run("shut out", () -> socket.shutdownOutput());
        run("urgent", () -> socket.sendUrgentData(1));
        options(socket);
        run("connect", () -> socket.connect(null));
        run("connect", () -> socket.connect(new InetSocketAddress(HERE, 1), -1));
        run("connect", () -> socket.connect(new SocketAddress() {}));
        run("bind", () -> socket.bind(new SocketAddress() {}));
        run("bind", () -> socket.bind(InetSocketAddress.createUnresolved("nix", 1)));
        run("bind", () -> socket.bind(null));
        state("bound", socket);
        run("bind", () -> socket.bind(null));
        socket.close();
        socket.close();
        state("closed", socket);
        options(socket);
        show("in", () -> socket.getInputStream());
        show("out", () -> socket.getOutputStream());
        run("shut in", () -> socket.shutdownInput());
        run("shut out", () -> socket.shutdownOutput());
        run("connect", () -> socket.connect(new InetSocketAddress(HERE, 1)));
        run("bind", () -> socket.bind(null));

        Socket unknown = new Socket();
        run("unknown", () -> unknown.connect(InetSocketAddress.createUnresolved("nix.invalid", 1)));
        state("unknown", unknown);
        run("again", () -> unknown.connect(new InetSocketAddress(HERE, 1)));
        int free;
        try (ServerSocket server = new ServerSocket(0, 1, HERE)) {
            free = note(server.getLocalPort());
        }
        Socket refused = new Socket();
        run("refused", () -> refused.connect(new InetSocketAddress(HERE, free)));
        state("refused", refused);
        run("again", () -> refused.connect(new InetSocketAddress(HERE, free)));
        Socket slow = new Socket();
        run("refused", () -> slow.connect(new InetSocketAddress("127.0.0.1", free), 5000));
        run("refused", () -> new Socket("127.0.0.1", free));
        run("refused", () -> new Socket(HERE, free));
        run("unknown", () -> new Socket("nix.invalid", free));
        run("nobody", () -> new Socket((InetAddress) null, 1));
        run("nobody", () -> new Socket("127.0.0.1", 1, (InetAddress) null, -1));
        run("port", () -> new Socket("127.0.0.1", 65536));
        run("proxy", () -> new Socket((Proxy) null));
        state("direct", new Socket(Proxy.NO_PROXY));
        run("foreign", () -> new Socket().bind(new InetSocketAddress("192.0.2.1", 0)));
    }

    /** On all addresses. macOS can give it a port that another program has on 127.0.0.1 alone, and that one would get the connections. */
    private static ServerSocket everywhere() throws IOException {
        while (true) {
            ServerSocket all = new ServerSocket(0, 0);
            try (ServerSocket other = new ServerSocket(all.getLocalPort(), 1, InetAddress.getByName("127.0.0.1"))) {
                return all;
            } catch (BindException e) {
                all.close();
            }
        }
    }

    private static void servers() throws IOException {
        ServerSocket server = new ServerSocket();
        state("new server", server);
        run("accept", () -> server.accept());
        show("timeout", () -> server.getSoTimeout());
        run("set timeout", () -> server.setSoTimeout(-1));
        run("set timeout", () -> server.setSoTimeout(30));
        show("timeout", () -> server.getSoTimeout());
        show("reuse", () -> server.getReuseAddress());
        run("set reuse", () -> server.setReuseAddress(false));
        show("reuse", () -> server.getReuseAddress());
        run("set reuse", () -> server.setReuseAddress(true));
        run("set receive", () -> server.setReceiveBufferSize(50000));
        run("set receive", () -> server.setReceiveBufferSize(0));
        show("receive", () -> server.getReceiveBufferSize() >= 50000);
        run("preferences", () -> server.setPerformancePreferences(1, 2, 3));
        show("option", () -> server.getOption(StandardSocketOptions.SO_REUSEADDR));
        show("option", () -> server.setOption(StandardSocketOptions.SO_REUSEPORT, false) == server);
        show("option", () -> server.getOption(StandardSocketOptions.TCP_NODELAY));
        run("bind", () -> server.bind(new SocketAddress() {}));
        run("bind", () -> server.bind(InetSocketAddress.createUnresolved("nix", 1)));
        run("bind", () -> server.bind(new InetSocketAddress("192.0.2.1", 0)));
        state("not bound", server);
        run("bind", () -> server.bind(null));
        state("bound", server);
        run("bind", () -> server.bind(null));
        run("accept", () -> server.accept());
        run("used", () -> new ServerSocket(server.getLocalPort()));
        server.close();
        server.close();
        state("closed server", server);
        run("accept", () -> server.accept());
        run("bind", () -> server.bind(null));
        run("timeout", () -> server.setSoTimeout(1));
        show("timeout", () -> server.getSoTimeout());
        show("reuse", () -> server.getReuseAddress());
        show("receive", () -> server.getReceiveBufferSize());
        show("option", () -> server.getOption(StandardSocketOptions.SO_REUSEADDR));
        run("port", () -> new ServerSocket(-1));
        run("port", () -> new ServerSocket(65536));
        try (ServerSocket six = new ServerSocket(0, 5, InetAddress.getByName("::1"))) {
            state("six", six);
            try (Socket client = new Socket(InetAddress.getByName("::1"), six.getLocalPort()); Socket other = six.accept()) {
                state("client", client);
                state("other", other);
            }
        }
        try (ServerSocket any = new ServerSocket(0, 5, InetAddress.getByName("::"))) {
            state("any", any);
            TreeSet<String> names = new TreeSet<>();
            for (SocketOption<?> option : any.supportedOptions()) if (!option.name().startsWith("TCP_")) names.add(option.name());
            System.out.println(names);
            show("class", () -> any.getOption(StandardSocketOptions.IP_TOS));
            show("set class", () -> any.setOption(StandardSocketOptions.IP_TOS, 8) == any);
            show("class", () -> any.getOption(StandardSocketOptions.IP_TOS));
            show("reuse", () -> any.getOption(StandardSocketOptions.SO_REUSEPORT));
            show("alive", () -> any.getOption(StandardSocketOptions.SO_KEEPALIVE));
        }
        try (Socket any = new Socket()) {
            any.bind(new InetSocketAddress(InetAddress.getByName("::"), 0));
            state("any", any);
        }
        try (ServerSocket all = everywhere()) {
            state("all", all);
            try (Socket client = new Socket("127.0.0.1", all.getLocalPort(), InetAddress.getByName("127.0.0.1"), 0); Socket other = all.accept()) {
                state("client", client);
                state("other", other);
            }
        }
    }

    private static void pair() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 5, HERE)) {
            note(server.getLocalPort());
            Socket client = new Socket(HERE, server.getLocalPort());
            Socket other = server.accept();
            state("client", client);
            state("other", other);
            run("connect", () -> client.connect(new InetSocketAddress(HERE, 1)));
            run("bind", () -> client.bind(null));
            options(client);
            client.setOption(StandardSocketOptions.SO_LINGER, -1);
            InputStream in = client.getInputStream();
            OutputStream out = other.getOutputStream();
            show("in", () -> client.getInputStream() == in);
            show("out", () -> other.getOutputStream() == out);
            show("available", () -> in.available());
            out.write(new byte[] {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12});
            out.write(255);
            // The last byte can come later than the others.
            while (in.available() < 13) Thread.sleep(1);
            show("read", () -> in.read());
            show("available", () -> in.available());
            byte[] bytes = new byte[6];
            show("read", () -> in.read(bytes, 1, 4) + Arrays.toString(bytes));
            show("nothing", () -> in.read(bytes, 6, 0));
            for (int[] range : new int[][] {{-1, 1}, {0, 7}, {6, 1}, {7, 0}, {0, -1}}) {
                show("range", () -> in.read(bytes, range[0], range[1]));
                run("range", () -> out.write(bytes, range[0], range[1]));
            }
            show("null", () -> in.read(null));
            run("null", () -> out.write(null));
            show("skip", () -> in.skip(3) + " " + in.skip(0) + " " + in.skip(-4));
            show("mark", () -> in.markSupported());
            run("reset", () -> in.reset());
            show("read", () -> in.read(bytes) + Arrays.toString(bytes));
            client.setSoTimeout(20);
            show("late", () -> in.read());
            show("late", () -> in.read(bytes));
            client.setSoTimeout(0);
            run("urgent", () -> other.sendUrgentData(65));
            show("urgent", () -> in.read());
            out.write(7);
            other.shutdownOutput();
            state("shut", other);
            run("shut", () -> other.shutdownOutput());
            run("write", () -> out.write(1));
            show("out", () -> other.getOutputStream());
            show("rest", () -> Arrays.toString(in.readAllBytes()));
            show("end", () -> in.read() + " " + in.read(bytes) + " " + in.available() + " " + in.skip(5));
            client.shutdownInput();
            state("shut", client);
            show("read", () -> in.read() + " " + in.available());
            show("in", () -> client.getInputStream());
            run("shut", () -> client.shutdownInput());
            client.getOutputStream().write(9);
            show("other", () -> other.getInputStream().read());
            run("close", () -> in.close());
            state("closed", client);
            run("close", () -> in.close());
            show("read", () -> in.read());
            show("available", () -> in.available());
            show("skip", () -> in.skip(1));
            run("write", () -> client.getOutputStream().write(1));
            show("end", () -> other.getInputStream().read());
            out.close();
            state("closed", other);
            run("write", () -> out.write(1));
            run("flush", () -> out.flush());
        }
    }

    private static int random(int[] state) {
        state[0] = state[0] * 1103515245 + 12345;
        return state[0] >>> 8;
    }

    private static void send(OutputStream out, int seed, int size) throws IOException {
        int[] state = {seed};
        byte[] bytes = new byte[70000];
        for (int sent = 0; sent < size; ) {
            int count = Math.min(size - sent, random(state) % bytes.length);
            for (int i = 0; i < count; i++) bytes[i] = (byte) (sent + i ^ seed);
            out.write(bytes, 0, count);
            sent += count;
        }
    }

    private static long receive(InputStream in, int seed) throws IOException {
        byte[] bytes = new byte[50000];
        long total = 0;
        for (int count; (count = in.read(bytes)) >= 0; ) {
            for (int i = 0; i < count; i++) if (bytes[i] != (byte) (total + i ^ seed)) throw new IOException("wrong byte at " + (total + i));
            total += count;
        }
        return total;
    }

    /** Both sides write more than the system keeps. */
    private static void much() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 50, HERE)) {
            note(server.getLocalPort());
            Thread[] threads = new Thread[8];
            String[] results = new String[threads.length];
            for (int i = 0; i < threads.length; i++) {
                int n = i;
                threads[i] = new Thread(() -> {
                    try (Socket socket = new Socket(HERE, server.getLocalPort())) {
                        socket.getOutputStream().write(n);
                        Thread writer = new Thread(() -> {
                            try {
                                send(socket.getOutputStream(), n, 1_000_000 + n);
                                socket.shutdownOutput();
                            } catch (IOException e) {
                                results[n] = e.toString();
                            }
                        });
                        writer.start();
                        long received = receive(socket.getInputStream(), n + 100);
                        writer.join();
                        results[n] = results[n] + " " + received;
                    } catch (IOException | InterruptedException e) {
                        results[n] = e.toString();
                    }
                });
                threads[i].start();
            }
            Thread[] answers = new Thread[threads.length];
            long[] totals = new long[threads.length];
            for (int i = 0; i < threads.length; i++) {
                Socket socket = server.accept();
                int n = socket.getInputStream().read();
                answers[n] = new Thread(() -> {
                    try (socket) {
                        send(socket.getOutputStream(), n + 100, 900_000 + n);
                        socket.shutdownOutput();
                        totals[n] = receive(socket.getInputStream(), n);
                    } catch (IOException e) {
                        System.out.println(e);
                    }
                });
                answers[n].start();
            }
            for (Thread thread : threads) thread.join();
            for (Thread thread : answers) thread.join();
            System.out.println(Arrays.toString(results) + " " + Arrays.toString(totals));
        }
    }

    /** Another thread closes what one waits for. */
    private static void closed() throws Exception {
        ServerSocket server = new ServerSocket(0, 5, HERE);
        note(server.getLocalPort());
        Socket client = new Socket(HERE, server.getLocalPort());
        Socket other = server.accept();
        String[] results = new String[4];
        Call[] calls = {server::accept, () -> client.getInputStream().read(), () -> {
            send(other.getOutputStream(), 1, 100_000_000);
            return null;
        }, () -> {
            client.setSoTimeout(100_000);
            return client.getInputStream().read();
        }};
        for (int i : new int[] {0, 1}) {
            Thread thread = new Thread(() -> {
                try {
                    results[i] = String.valueOf(calls[i].run());
                } catch (Exception e) {
                    results[i] = e.toString();
                }
            });
            thread.start();
            Thread.sleep(50);
            System.out.println(thread.getState() == Thread.State.TERMINATED);
            if (i == 0) server.close();
            else client.close();
            thread.join();
            System.out.println(results[i]);
        }
        show("gone", () -> {
            try {
                // The answer that nobody is there takes a moment.
                for (int i = 0; i < 100; i++) {
                    other.getOutputStream().write(new byte[1000]);
                    Thread.sleep(1);
                }
            } catch (SocketException e) {
                return "one of two messages";
            }
            return null;
        });
        show("gone", () -> other.getInputStream().read());
        other.close();
        for (int i : new int[] {2, 3}) {
            try (ServerSocket again = new ServerSocket(0, 5, HERE); Socket one = new Socket(HERE, again.getLocalPort()); Socket two = again.accept()) {
                Thread thread = new Thread(() -> {
                    try {
                        if (i == 2) send(one.getOutputStream(), 1, 100_000_000);
                        else {
                            one.setSoTimeout(100_000);
                            results[i] = String.valueOf(one.getInputStream().read());
                        }
                    } catch (Exception e) {
                        results[i] = e.toString();
                    }
                });
                thread.start();
                Thread.sleep(50);
                one.close();
                thread.join();
                System.out.println(results[i]);
            }
        }
    }

    /** The other side ends without a word. */
    private static void reset() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 5, HERE); Socket one = new Socket(HERE, server.getLocalPort()); Socket two = server.accept()) {
            two.setSoLinger(true, 0);
            two.close();
            InputStream in = one.getInputStream();
            show("reset", () -> in.read());
            show("reset", () -> in.read());
            show("available", () -> in.available());
            run("write", () -> one.getOutputStream().write(1));
        }
    }

    public static void main(String[] args) throws Exception {
        unconnected();
        servers();
        pair();
        much();
        closed();
        reset();
        try {
            throw new SocketException("end");
        } catch (IOException e) {
            System.out.println(e);
        }
    }
}
