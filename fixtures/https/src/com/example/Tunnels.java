package com.example;

import static com.example.Main.show;
import static com.example.Main.text;

import java.io.IOException;
import java.io.OutputStream;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.CookieManager;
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
import java.util.List;
import javax.net.ssl.HttpsURLConnection;

/** HTTPS through a proxy, which only passes on what it cannot read. */
final class Tunnels {
    private Tunnels() {}

    private static final String OK = "HTTP/1.1 200 Connection established\r\n\r\n";
    private static int asked;

    /** Each connection gets the next answer, and the last one again. After a 200 it passes on. */
    private static final class Tunnel implements AutoCloseable {
        private final ServerSocket server = new ServerSocket(0, 0, InetAddress.getLoopbackAddress());
        private final String[] answers;
        private final List<String> log = new ArrayList<>();
        private int count;

        Tunnel(String... answers) throws IOException {
            this.answers = answers;
            start(() -> {
                try {
                    while (true) {
                        Socket one = server.accept();
                        String answer = answers[Math.min(count++, answers.length - 1)];
                        start(() -> talk(one, answer));
                    }
                } catch (IOException e) {
                    // It is closed.
                }
            });
        }

        private static void start(Runnable what) {
            Thread thread = new Thread(what);
            thread.setDaemon(true);
            thread.start();
        }

        private void talk(Socket one, String answer) {
            try {
                StringBuilder head = new StringBuilder();
                while (head.indexOf("\r\n\r\n") < 0) {
                    int next = one.getInputStream().read();
                    if (next < 0) {
                        one.close();
                        return;
                    }
                    head.append((char) next);
                }
                synchronized (log) {
                    log.add(head.toString().trim().replace("\r\n", " | "));
                }
                one.getOutputStream().write(answer.getBytes(StandardCharsets.ISO_8859_1));
                if (!answer.startsWith("HTTP/1.1 200")) {
                    one.close();
                    return;
                }
                String there = head.substring(8, head.indexOf(" HTTP"));
                try (Socket other = new Socket(Proxy.NO_PROXY)) {
                    other.connect(new InetSocketAddress("localhost", Integer.parseInt(there.substring(there.indexOf(':') + 1))));
                    Thread back = new Thread(() -> pass(other, one));
                    back.start();
                    pass(one, other);
                    back.join();
                }
                one.close();
            } catch (IOException | InterruptedException e) {
                // Nobody is there, or one of them is gone.
                end(one);
            }
        }

        /** Reads the rest first, since the other side would get an error for it. */
        private static void end(Socket one) {
            try {
                one.shutdownOutput();
                one.getInputStream().readAllBytes();
            } catch (IOException e) {
                // It is gone too.
            }
            try {
                one.close();
            } catch (IOException e) {
                // It is closed.
            }
        }

        private static void pass(Socket from, Socket to) {
            try {
                from.getInputStream().transferTo(to.getOutputStream());
                to.shutdownOutput();
            } catch (IOException e) {
                // One of them is closed.
            }
        }

        Proxy proxy() {
            return new Proxy(Proxy.Type.HTTP, new InetSocketAddress("localhost", server.getLocalPort()));
        }

        HttpsURLConnection to(int port, String path) throws IOException {
            return (HttpsURLConnection) new URL("https://localhost:" + port + path).openConnection(proxy());
        }

        /** What was asked for, without what is another one each time. */
        void print() {
            synchronized (log) {
                for (String one : log) System.out.println("  " + Main.plain(one).replaceAll("(cnonce|response)=\"[0-9a-fA-Z]+\"", "$1").replaceAll("Java/[0-9.]+", "Java"));
                log.clear();
            }
        }

        public void close() throws IOException {
            server.close();
        }
    }

    private static String no(String words) {
        return "HTTP/1.1 407 Say who\r\nProxy-Authenticate: " + words + "\r\nContent-Length: 0\r\n\r\n";
    }

    private static void one(String what, int port, String path, String... answers) throws IOException {
        try (Tunnel tunnel = new Tunnel(answers)) {
            asked = 0;
            HttpsURLConnection one = tunnel.to(port, path);
            show(what, () -> text(one));
            show(what + " fields", () -> one.getHeaderFields().size());
            show(what + " code", one::getResponseCode);
            show(what + " again", () -> text(one));
            System.out.println(one.usingProxy() + " " + asked);
            tunnel.print();
        }
    }

    static void all(int[] ports) throws Exception {
        int good = ports[0];
        one("tunnel", good, "/a?b", OK);
        one("tunnel gone", good, "/gone", OK);
        one("tunnel refused", good, "/", "HTTP/1.1 403 Never\r\nX-Why: so\r\nContent-Length: 3\r\n\r\nno!");
        one("tunnel moved", good, "/", "HTTP/1.1 302 Moved\r\nLocation: https://localhost:1/\r\nContent-Length: 0\r\n\r\n");
        one("tunnel without words", good, "/", no("Digest realm=\"r\", nonce=\"n\""));
        one("tunnel to nobody", 1, "/", OK);
        one("tunnel to another name", ports[1], "/", OK);
        one("tunnel to an unknown authority", ports[4], "/", OK);
        requests(good);
        words(good);
        others(good);
    }

    private static void requests(int good) throws Exception {
        try (Tunnel tunnel = new Tunnel(OK)) {
            for (int i = 0; i < 3; i++) show("tunnel kept", () -> text(tunnel.to(good, "/kept")));
            tunnel.print();
        }
        for (int i = 0; i < 3; i++) {
            int way = i;
            try (Tunnel tunnel = new Tunnel(OK)) {
                HttpsURLConnection one = tunnel.to(good, "/post");
                one.setDoOutput(true);
                if (way == 1) one.setFixedLengthStreamingMode(4);
                if (way == 2) one.setChunkedStreamingMode(100);
                // The proxy does not see it.
                one.setRequestProperty("X-Own", "secret");
                one.setRequestProperty("User-Agent", "own");
                show("tunnel sent " + way, () -> {
                    try (OutputStream out = one.getOutputStream()) {
                        out.write("data".getBytes());
                    }
                    return text(one) + " " + one.usingProxy() + " " + one.getCipherSuite().startsWith("TLS_");
                });
                tunnel.print();
            }
        }
        try (Tunnel tunnel = new Tunnel(OK)) {
            show("tunnel by the selector", () -> {
                ProxySelector old = ProxySelector.getDefault();
                ProxySelector.setDefault(new ProxySelector() {
                    public List<Proxy> select(URI uri) {
                        System.out.println("select " + Main.plain(uri));
                        return List.of(tunnel.proxy());
                    }

                    public void connectFailed(URI uri, SocketAddress address, IOException e) {}
                });
                try {
                    return text(Main.to(good, "/selected"));
                } finally {
                    ProxySelector.setDefault(old);
                }
            });
            tunnel.print();
        }
        try (Tunnel tunnel = new Tunnel("HTTP/1.1 200 OK\r\nSet-Cookie: from=proxy; Path=/\r\n\r\n")) {
            CookieHandler.setDefault(new CookieManager());
            show("tunnel with a cookie", () -> text(tunnel.to(good, "/cookie")));
            System.out.println(((CookieManager) CookieHandler.getDefault()).getCookieStore().getCookies());
            CookieHandler.setDefault(null);
        }
    }

    private static void words(int good) throws Exception {
        Authenticator.setDefault(new Authenticator() {
            protected PasswordAuthentication getPasswordAuthentication() {
                asked++;
                System.out.println("  for " + getRequestorType() + " " + getRequestingScheme() + " " + getRequestingPrompt() + " " + getRequestingProtocol() + " " + getRequestingHost() + " " + Main.plain(getRequestingURL()));
                return new PasswordAuthentication("me", "word".toCharArray());
            }
        });
        String digest = "Digest realm=\"tunnel\", nonce=\"n\", qop=\"auth\"";
        one("tunnel with words", good, "/in", no(digest), OK);
        one("tunnel with new words", good, "/in", no(digest), no(digest.replace("n\"", "m\"")), OK);
        one("tunnel with old words", good, "/in", no(digest), no(digest.replace("n\"", "o\", stale=true")), OK);
        // Java does not say them so that everybody could read them.
        one("tunnel with open words", good, "/in", no("Basic realm=\"open\""), OK);
        one("tunnel with both", good, "/in", no("Basic realm=\"open\"\r\nProxy-Authenticate: " + digest), OK);
        try (Tunnel tunnel = new Tunnel(no(digest), OK)) {
            for (int i = 0; i < 2; i++) {
                String path = "/known" + i;
                show("tunnel with known words", () -> {
                    HttpsURLConnection one = tunnel.to(good, path);
                    one.setRequestProperty("Connection", "close");
                    return text(one);
                });
            }
            tunnel.print();
        }
        one("tunnel never", good, "/in", no(digest));
        Authenticator.setDefault(null);
    }

    /** The server names a proxy: nothing of the request may go to it without TLS. */
    private static void others(int good) throws Exception {
        for (String answer : new String[] {OK, "HTTP/1.1 502 Not now\r\nContent-Length: 0\r\n\r\n"}) {
            try (Tunnel tunnel = new Tunnel(answer)) {
                HttpsURLConnection one = Main.to(good, "/use/" + ((InetSocketAddress) tunnel.proxy().address()).getPort());
                one.setRequestProperty("X-Own", "secret");
                show("tunnel named by the server", () -> text(one).replaceAll("[0-9]+", ""));
                show("code", ((HttpURLConnection) one)::getResponseCode);
                System.out.println(one.usingProxy());
                tunnel.print();
            }
        }
    }
}
