package com.example;

import java.io.IOException;
import java.net.Authenticator;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Connections through a proxy, which is in the program, follows a script and writes down what it gets. */
public final class Main {
    private static final String IP = "0a0b0c0d", OK = "05000001" + IP + "1234", NO = "< 0500 < 05050001" + IP + "1234 .";
    private static final String GOOD = "< 0500 < " + OK + " echo";
    private static final List<String> log = new ArrayList<>();
    private static final List<Thread> threads = new ArrayList<>();
    /** The one that reads the system properties. */
    private static final ProxySelector first = ProxySelector.getDefault();
    private static ServerSocket server;
    private static String[] script;
    private static int next;

    private interface Action {
        Object run() throws Exception;
    }

    public static void main(String[] args) throws Exception {
        ProxySelector.setDefault(null);
        server = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        Thread accepting = new Thread(() -> {
            try {
                while (true) {
                    Socket one = server.accept();
                    synchronized (log) {
                        String steps = script[Math.min(next++, script.length - 1)];
                        Thread thread = new Thread(() -> serve(one, steps));
                        threads.add(thread);
                        thread.start();
                    }
                }
            } catch (IOException e) {
                // The end of the program.
            }
        });
        accepting.start();
        targets();
        answers();
        words();
        versionFour();
        selected();
        states();
        tunnels();
        web();
        server.close();
        accepting.join();
    }

    /** "<" reads what is there, "." ends the connection, "echo" sends everything back, and digits are sent. */
    private static void serve(Socket one, String steps) {
        try (one) {
            byte[] some = new byte[2000];
            for (String step : steps.split(" ")) {
                if (step.equals("<")) {
                    int count = one.getInputStream().read(some);
                    if (count < 0) return;
                    add("< " + hex(some, count));
                } else if (step.equals(".")) {
                    one.shutdownOutput();
                } else if (step.equals("echo")) {
                    for (int n; (n = one.getInputStream().read(some)) >= 0;) one.getOutputStream().write(some, 0, n);
                } else if (!step.isEmpty()) {
                    one.getOutputStream().write(bytes(step));
                }
            }
            while (one.getInputStream().read(some) >= 0) {
                // Until the other side ends it.
            }
        } catch (IOException e) {
            // The other side is gone.
        }
    }

    private static void add(String line) {
        synchronized (log) {
            log.add(line);
        }
    }

    private static String hex(byte[] some, int count) {
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < count; i++) all.append(String.format("%02x", some[i]));
        return all.toString();
    }

    private static byte[] bytes(String hex) {
        byte[] all = new byte[hex.length() / 2];
        for (int i = 0; i < all.length; i++) all[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        return all;
    }

    private static String hex(String text) {
        byte[] all = text.getBytes(StandardCharsets.ISO_8859_1);
        return hex(all, all.length);
    }

    private static String plain(Object what) {
        return String.valueOf(what).replace(":" + server.getLocalPort(), ":P").replace("port=" + server.getLocalPort(), "port=P").replaceAll("localport=[0-9]+", "localport=L");
    }

    private static void show(String what, Action action) {
        try {
            System.out.println("  " + what + ": " + plain(action.run()));
        } catch (Throwable e) {
            System.out.print("  " + what);
            for (Throwable cause = e; cause != null; cause = cause.getCause()) System.out.print(" ! " + plain(cause));
            System.out.println();
        }
    }

    private static void begin(String name, String... steps) {
        System.out.println("== " + name);
        synchronized (log) {
            script = steps;
            next = 0;
        }
    }

    /** What the proxy got. All connections of the program have to be closed. */
    private static void end() throws Exception {
        List<Thread> all;
        synchronized (log) {
            all = new ArrayList<>(threads);
            threads.clear();
        }
        for (Thread thread : all) thread.join();
        synchronized (log) {
            for (String line : log) System.out.println("  " + (line.startsWith("< 47") || line.startsWith("< 434f") ? new String(bytes(line.substring(2)), StandardCharsets.ISO_8859_1).trim().replace("\r\n", " | ").replaceAll("Java/17[0-9.]*", "Java/17") : line));
            log.clear();
        }
    }

    private static String state(Socket s) {
        return s + " " + s.isConnected() + s.isBound() + s.isClosed() + " " + s.getInetAddress() + " " + (s.getPort() == server.getLocalPort() ? "P" : "" + s.getPort()) + " " + s.getRemoteSocketAddress();
    }

    private static void one(String name, Proxy proxy, SocketAddress to, int timeout, String... steps) throws Exception {
        begin(name, steps);
        try (Socket s = proxy == null ? new Socket() : new Socket(proxy)) {
            show("connect", () -> {
                s.connect(to, timeout);
                s.getOutputStream().write("hello".getBytes(StandardCharsets.UTF_8));
                return new String(s.getInputStream().readNBytes(5), StandardCharsets.UTF_8);
            });
            show("state", () -> state(s));
            show("again", () -> {
                s.connect(to, timeout);
                return "ok";
            });
        }
        end();
    }

    private static Proxy proxy(Proxy.Type type) {
        return new Proxy(type, new InetSocketAddress("127.0.0.1", server.getLocalPort()));
    }

    private static Proxy socks() {
        return proxy(Proxy.Type.SOCKS);
    }

    private static InetSocketAddress name(String host, int port) {
        return InetSocketAddress.createUnresolved(host, port);
    }

    private static InetSocketAddress far() throws IOException {
        return new InetSocketAddress(InetAddress.getByAddress(new byte[] {10, 1, 2, 3}), 7777);
    }

    private static InetSocketAddress far6() throws IOException {
        return new InetSocketAddress(InetAddress.getByName("2001:db8::5"), 81);
    }

    private static void targets() throws Exception {
        one("address", socks(), far(), 0, GOOD);
        one("name", socks(), name("some.example", 80), 0, GOOD);
        one("address with a name", socks(), new InetSocketAddress(InetAddress.getByAddress("some.example", new byte[] {10, 1, 2, 3}), 65535), 0, GOOD);
        one("IPv6", socks(), far6(), 0, GOOD);
        one("other letters", socks(), name("b\u00fccher.\u65e5\u672c", 81), 0, GOOD);
        one("long name", socks(), name("a".repeat(255), 81), 0, GOOD);
        one("too long name", socks(), name("a".repeat(256), 81), 0, GOOD);
        one("proxy with a name", new Proxy(Proxy.Type.SOCKS, name("localhost", server.getLocalPort())), far(), 0, GOOD);
        one("no proxy there", new Proxy(Proxy.Type.SOCKS, new InetSocketAddress("127.0.0.1", 1)), far(), 0, GOOD);
    }

    private static void answers() throws Exception {
        one("bound to a name", socks(), far(), 0, "< 0500 < 0500000304616263641234 echo");
        one("bound to IPv6", socks(), far(), 0, "< 0500 < 05000004" + "ab".repeat(16) + "1234 echo");
        one("bound to something", socks(), far(), 0, "< 0500 < 05000009" + IP + "1234 .");
        for (int code = 1; code < 10; code++) one("code " + code, socks(), far(), 0, "< 0500 < " + String.format("05%02x0001", code) + IP + "1234 .");
        for (String part : new String[] {"", "0500", "05000001" + IP + "12", "0500000304", "05000004ab"}) one("part " + part, socks(), far(), 0, "< 0500 < " + part + " .");
        for (String method : new String[] {"05", "05ff", "0507"}) one("method " + method, socks(), far(), 0, "< " + method + " .");
        one("silence", socks(), far(), 100, "<");
        one("silence after the method", socks(), far(), 100, "< 0500 <");
        one("version 4", socks(), far(), 0, "< 0400 < 005a000000000000 echo", "< 005a000000000000 echo");
        one("version 4 later", socks(), far(), 0, "< 0400 .", "< 005a000000000000 echo");
    }

    private static void words() throws Exception {
        for (String user : new String[] {"", "me", "us\u00fc\u65e5", "u".repeat(255), "u".repeat(256)}) {
            Authenticator.setDefault(new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                    System.out.println("  asked " + getRequestingHost() + " " + getRequestingSite() + " " + (getRequestingPort() == server.getLocalPort()) + " " + getRequestingProtocol() + " " + getRequestingPrompt() + " " + getRequestingScheme() + " " + getRequestingURL() + " " + getRequestorType());
                    return new PasswordAuthentication(user, "\u00fcw\u65e5".toCharArray());
                }
            });
            one("words of " + user.length(), socks(), far(), 0, "< 0502 < 0100 < " + OK + " echo");
        }
        one("wrong words", socks(), far(), 0, "< 0502 < 0101 .");
        one("half an answer", socks(), far(), 0, "< 0502 < 01 .");
        Authenticator.setDefault(null);
        one("nobody to ask", socks(), far(), 0, "< 0502 < 0100 < " + OK + " echo");
    }

    private static void versionFour() throws Exception {
        String good = "< 005a0102" + IP + " echo";
        System.setProperty("socksProxyVersion", "4");
        System.setProperty("socksProxyHost", "127.0.0.1");
        System.setProperty("socksProxyPort", "" + server.getLocalPort());
        ProxySelector.setDefault(first);
        one("4 address", null, far(), 0, good);
        one("4 name", null, name("some.example", 80), 0, good);
        one("4 IPv6", null, far6(), 0, good);
        for (int code = 0x59; code < 0x5f; code++) one("4 code " + code, null, far(), 0, "< " + String.format("00%02x0102", code) + IP + " .");
        one("4 part", null, far(), 0, "< 005a01 .");
        one("4 given", socks(), far(), 0, good);
        System.clearProperty("socksProxyVersion");
        one("5 again", null, far(), 0, GOOD);
        System.clearProperty("socksProxyHost");
        System.clearProperty("socksProxyPort");
    }

    private static void select(Object what) {
        ProxySelector.setDefault(new ProxySelector() {
            @Override
            @SuppressWarnings("unchecked")
            public List<Proxy> select(URI uri) {
                System.out.println("  select " + uri + " " + uri.getHost());
                if (what instanceof RuntimeException e) throw e;
                return (List<Proxy>) what;
            }

            @Override
            public void connectFailed(URI uri, SocketAddress address, IOException e) {
                System.out.println("  failed " + uri + " " + plain(address) + " " + e);
            }
        });
    }

    private static void selected() throws Exception {
        Proxy gone = new Proxy(Proxy.Type.SOCKS, new InetSocketAddress("127.0.0.1", 1)), http = new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", 1));
        // Nothing listens at the port 1, so a connection without a proxy fails.
        InetSocketAddress near = new InetSocketAddress("127.0.0.1", 1);
        Object[] all = {null, List.of(), List.of(Proxy.NO_PROXY), List.of(socks()), List.of(gone, socks()), List.of(gone, Proxy.NO_PROXY), List.of(gone), List.of(http, socks()), Arrays.asList(gone, null), new IllegalArgumentException("wrong"), new IllegalStateException("state")};
        for (int i = 0; i < all.length; i++) {
            select(all[i]);
            one("selected " + i, null, near, 0, GOOD);
        }
        select(List.of(socks(), Proxy.NO_PROXY));
        one("selected one refuses", null, near, 0, NO);
        one("selected for a name", null, name("some_ex ample", 5), 0, GOOD);
        one("selected for IPv6", null, far6(), 0, GOOD);
        one("given none", Proxy.NO_PROXY, near, 0, GOOD);
        begin("constructor", GOOD);
        show("constructor", () -> {
            try (Socket s = new Socket("localhost", 1)) {
                return state(s);
            }
        });
        end();
        ProxySelector.setDefault(null);
        one("no selector", null, near, 0, GOOD);
    }

    private static void states() throws Exception {
        begin("states", GOOD);
        try (Socket s = new Socket(socks())) {
            show("bind", () -> {
                s.bind(new InetSocketAddress("127.0.0.1", 0));
                s.setTcpNoDelay(true);
                s.setSoTimeout(12345);
                return state(s);
            });
            show("connect", () -> {
                s.connect(far());
                return state(s);
            });
            show("options", () -> s.getTcpNoDelay() + " " + s.getSoTimeout());
            show("end", () -> {
                s.shutdownOutput();
                return s.getInputStream().read();
            });
        }
        end();
        show("null", () -> new Socket((Proxy) null));
        show("null address", () -> {
            new Socket(socks()).connect(null);
            return "ok";
        });
        show("closed", () -> {
            Socket s = new Socket(socks());
            s.close();
            s.connect(far());
            return "ok";
        });
    }

    /** Sockets through an HTTP proxy. */
    private static void tunnels() throws Exception {
        String good = "< " + hex("HTTP/1.1 200 OK\r\n\r\n") + " echo";
        Proxy http = proxy(Proxy.Type.HTTP);
        one("http address", http, far(), 0, good);
        one("http name", http, name("some.example", 5), 0, good);
        one("http IPv6", http, far6(), 0, good);
        one("http refuses", http, far(), 0, "< " + hex("HTTP/1.1 403 No\r\nContent-Length: 0\r\n\r\n") + " .");
        one("http not there", new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", 1)), far(), 0, good);
        begin("http options", good);
        try (Socket s = new Socket(http)) {
            s.setSoTimeout(12345);
            s.setKeepAlive(true);
            s.connect(far());
            show("options", () -> s.getSoTimeout() + " " + s.getKeepAlive() + " " + s.getTcpNoDelay());
        }
        end();
    }

    private static void web() throws Exception {
        String answer = "< 0500 < " + OK + " < " + hex("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nOK") + " .";
        for (int way = 0; way < 3; way++) {
            boolean isGiven = way == 0;
            select(way == 2 ? List.of(socks(), socks()) : List.of(socks()));
            for (String url : new String[] {"http://some.example/a?b", "http://10.1.2.3:81/", "http://[2001:db8::5]/"}) {
                begin("web " + way + " " + url, way == 2 ? new String[] {NO, answer} : new String[] {answer});
                show("get", () -> {
                    HttpURLConnection c = (HttpURLConnection) (isGiven ? new URL(url).openConnection(socks()) : new URL(url).openConnection());
                    return c.getResponseCode() + " " + new String(c.getInputStream().readAllBytes(), StandardCharsets.UTF_8) + " " + c.usingProxy();
                });
                end();
            }
        }
        begin("web refused", NO);
        show("get", () -> new URL("http://10.1.2.3/").openConnection().getInputStream().read());
        end();
        begin("web, HTTPS refused", NO);
        show("get", () -> new URL("https://10.1.2.3/").openConnection(socks()).getInputStream().read());
        end();
        ProxySelector.setDefault(null);
    }
}
