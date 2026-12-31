package com.example;

import java.io.IOException;
import java.io.InputStream;
import java.net.Authenticator;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import javax.net.ssl.SSLContext;

/** The same servers for `java.net.http`. */
class Client {
    private static HttpClient.Builder builder() {
        return HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1);
    }

    private static HttpRequest.Builder to(int port, String path) {
        return HttpRequest.newBuilder(URI.create("https://localhost:" + port + path));
    }

    private static String text(HttpClient client, HttpRequest.Builder request) throws IOException, InterruptedException {
        HttpResponse<String> response = client.send(request.build(), BodyHandlers.ofString());
        return response.statusCode() + " " + response.body();
    }

    /** Passes on what comes, after it has said what it was asked for. */
    private static int proxy(List<String> asked, String answer) throws IOException {
        ServerSocket server = new ServerSocket(0, 0, InetAddress.getLoopbackAddress());
        Thread thread = new Thread(() -> {
            try (server; Socket one = server.accept()) {
                StringBuilder head = new StringBuilder();
                while (head.indexOf("\r\n\r\n") < 0) head.append((char) one.getInputStream().read());
                synchronized (asked) {
                    asked.add(Main.plain(head).trim().replace("\r\n", " | "));
                }
                one.getOutputStream().write(("HTTP/1.1 " + answer + "\r\nContent-Length: 0\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
                if (!answer.startsWith("200")) return;
                String there = head.substring(8, head.indexOf(" HTTP"));
                try (Socket other = new Socket("localhost", Integer.parseInt(there.substring(there.indexOf(':') + 1)))) {
                    Thread back = new Thread(() -> pass(other, one));
                    back.start();
                    pass(one, other);
                    back.join();
                }
            } catch (IOException | InterruptedException e) {
                System.out.println("proxy: " + e);
            }
        });
        thread.setDaemon(true);
        thread.start();
        return server.getLocalPort();
    }

    private static void pass(Socket from, Socket to) {
        try {
            from.getInputStream().transferTo(to.getOutputStream());
            to.shutdownOutput();
        } catch (IOException e) {
            // One of them is closed.
        }
    }

    static void all(int[] ports) throws Exception {
        HttpClient client = builder().followRedirects(HttpClient.Redirect.NORMAL).build();
        int good = ports[0];
        Main.show("client", () -> text(client, to(good, "/a/b?c")));
        Main.show("client POST", () -> text(client, to(good, "/a").POST(HttpRequest.BodyPublishers.ofString("some"))));
        Main.show("client large", () -> client.send(to(good, "/large").build(), BodyHandlers.ofByteArray()).body().length);
        Main.show("client moved", () -> text(client, to(good, "/moved")));
        Main.show("client moved to plain", () -> text(client, to(good, "/plain")));
        Main.show("client session", () -> {
            HttpResponse<Void> response = client.send(to(good, "/").build(), BodyHandlers.discarding());
            var session = response.sslSession().get();
            return session.getPeerHost() + " " + session.getProtocol().startsWith("TLSv1.") + " " + session.getCipherSuite().startsWith("TLS_") + " " + response.uri();
        });
        Main.show("client many", () -> {
            List<CompletableFuture<String>> all = new ArrayList<>();
            for (int i = 0; i < 20; i++) all.add(client.sendAsync(to(good, "/" + i).build(), BodyHandlers.ofString()).thenApply(HttpResponse::body));
            StringBuilder text = new StringBuilder();
            for (CompletableFuture<String> one : all) text.append(one.join());
            return text;
        });
        String[] names = {"another name", "names", "an old certificate", "an unknown authority", "a forged certificate", "no TLS"};
        for (int i = 0; i < names.length; i++) {
            int port = ports[i + 1];
            Main.show("client " + names[i], () -> text(client, to(port, "/")));
        }
        Main.show("client with a silent server", () -> text(client, to(ports[8], "/").timeout(Duration.ofMillis(200))));
        Main.show("client with one that ends", () -> text(client, to(ports[9], "/")));
        Main.show("client with its own context", () -> {
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, null, null);
            HttpClient own = builder().sslContext(context).build();
            return text(own, to(good, "/own")) + " " + (own.sslContext() == context);
        });
        Main.show("client stream", () -> {
            try (InputStream in = client.send(to(good, "/large").build(), BodyHandlers.ofInputStream()).body()) {
                return in.readNBytes(1000).length;
            }
        });
        List<String> asked = new ArrayList<>();
        for (String answer : List.of("200 OK", "403 Forbidden", "407 Proxy Authentication Required")) {
            int proxy = proxy(asked, answer);
            Main.show("client through a proxy that says " + answer, () -> text(builder().proxy(ProxySelector.of(new InetSocketAddress("localhost", proxy))).build(), to(good, "/far").header("User-Agent", "own").header("Proxy-Authorization", "own")));
        }
        int last = proxy(asked, "407 Proxy Authentication Required");
        Main.show("client with passwords through a proxy", () -> text(builder().authenticator(new Authenticator() {}).proxy(ProxySelector.of(new InetSocketAddress("localhost", last))).build(), to(good, "/far").header("Proxy-Authorization", "own")));
        synchronized (asked) {
            asked.forEach(System.out::println);
        }
    }
}
