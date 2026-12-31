package com.example;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletionException;

/** java.net.http with a server in the same program. */
public final class Main {
    interface Work {
        Object run() throws Exception;
    }

    static Server server;
    static HttpClient client;

    static void show(String what, Work work) {
        String result;
        try {
            result = String.valueOf(work.run());
        } catch (Throwable e) {
            result = problem(e);
        }
        // Which socket and which thread is not the same each time.
        result = result.replaceAll("SocketTube\\([0-9]+\\) \\[[^\\]]*\\] ", "");
        System.out.println(what + ": " + server.clean(result).replace("\r\n", "\\r\\n"));
    }

    static String problem(Throwable e) {
        // Java's request that took too long now and then also names the connection that it closed for this.
        return e.getCause() == null || e.getCause() == e || e.getClass() == HttpTimeoutException.class ? e.toString() : e + " from " + problem(e.getCause());
    }

    static HttpRequest.Builder to(String path) {
        return HttpRequest.newBuilder(URI.create(server.at(path))).timeout(Duration.ofSeconds(20));
    }

    static String ok(String body, String... fields) {
        StringBuilder all = new StringBuilder("HTTP/1.1 200 OK\r\n");
        for (String field : fields) all.append(field).append("\r\n");
        return all + "Content-Length: " + body.length() + "\r\n\r\n" + body;
    }

    static String text(HttpResponse<?> answer) {
        return answer + " " + answer.version() + " " + answer.headers() + " " + answer.body() + " " + answer.uri();
    }

    static void all(String what, HttpClient client, HttpRequest request) {
        System.out.println("== " + what);
        show("answer", () -> text(client.send(request, BodyHandlers.ofString())));
        System.out.println(server.log());
    }

    static void all(String what, HttpRequest.Builder request) {
        all(what, client, request.build());
    }

    private static void requests() {
        server.put("/", ok("hello", "Content-Type: text/plain", "X-Two: a", "x-two: b", "X-Empty:"));
        all("plain", to("/"));
        all("query", to("/a?b=c%20d&e#part"));
        all("no path", HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port)));
        all("fields", to("/").header("b", "1").header("A", "2").header("b", "3").header("User-Agent", "me").header("Accept", "x"));
        all("text", to("/").POST(BodyPublishers.ofString("s\u00f6me")));
        all("latin", to("/").POST(BodyPublishers.ofString("s\u00f6me", StandardCharsets.ISO_8859_1)));
        all("no body", to("/").POST(BodyPublishers.noBody()));
        all("empty", to("/").POST(BodyPublishers.ofString("")));
        all("bytes", to("/").PUT(BodyPublishers.ofByteArray(new byte[] {65, 66, 67, 68}, 1, 2)));
        all("delete", to("/").DELETE());
        all("stream", to("/").POST(BodyPublishers.ofInputStream(() -> new ByteArrayInputStream("streamed".getBytes()))));
        all("arrays", to("/").POST(BodyPublishers.ofByteArrays(List.of("ab".getBytes(), "".getBytes(), "cd".getBytes()))));
        all("concat", to("/").POST(BodyPublishers.concat(BodyPublishers.ofString("a"), BodyPublishers.ofString("bc"))));
        all("concat with a stream", to("/").POST(BodyPublishers.concat(BodyPublishers.ofString("a"), BodyPublishers.ofInputStream(() -> new ByteArrayInputStream("bc".getBytes())))));
        all("large", to("/").POST(BodyPublishers.ofByteArray(new byte[100_000])));
        all("large stream", to("/").POST(BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(new byte[50_000]))));
        all("other method", to("/").method("patch", BodyPublishers.ofString("x")));
        all("missing", to("/missing"));
        server.put("/continue", "?HTTP/1.1 100 Continue\r\n\r\n?" + ok("done"));
        all("expect", to("/continue").expectContinue(true).POST(BodyPublishers.ofString("x")));
        server.put("/head", "HTTP/1.1 200 OK\r\nContent-Length: 5\r\n\r\n");
        all("head", to("/head").method("HEAD", BodyPublishers.noBody()));
        all("after head", to("/"));
    }

    private static void answers() {
        for (int code : new int[] {101, 204, 206, 304, 400, 401, 407, 500}) {
            server.put("/code", "!HTTP/1.1 " + code + " Some words\r\n" + (code == 204 || code == 304 ? "\r\n" : "Content-Length: 4\r\n\r\nbody"));
            all("code " + code, to("/code"));
        }
        for (String start : new String[] {"HTTP/1.0 200 OK", "HTTP/1.1 200", "HTTP/1.1 200 ", "HTTP/1.1 abc", "HTTP/1.1  200 OK", "HTTP/2.0 200 OK", "ICY 200 OK", "nonsense", ""}) {
            server.put("/start", "!" + start + "\r\nA: b\r\n\r\nuntil the end");
            all("start " + start, to("/start"));
        }
        String[][] others = {
            {"chunks", "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n6;name=x\r\n world\r\n0\r\n\r\n"},
            {"fields after chunks", "!HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n0\r\nAfter: all\r\n\r\n"},
            {"bad chunks", "!HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\nzz\r\nhello\r\n0\r\n\r\n"},
            {"short chunks", "!HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n10\r\nhello"},
            {"short", "!HTTP/1.1 200 OK\r\nContent-Length: 10\r\n\r\nhello"},
            {"folded", ok("x", "A: 1", " folded", "C: 2")},
            {"no colon", "!" + ok("x", "B")},
            {"bad name", "!" + ok("x", "C : 2")},
            {"no name", "!" + ok("x", ": 2")},
            {"nothing", "!"},
            {"half", "!HTTP/1.1 200 OK\r\nCont"},
            {"bad length", "!HTTP/1.1 200 OK\r\nContent-Length: abc\r\n\r\nhello"},
            {"two lengths", "!HTTP/1.1 200 OK\r\nContent-Length: 5\r\nContent-Length: 6\r\n\r\nhello"},
            {"close", "!" + ok("x", "Connection: close")},
            {"length and chunks", "!HTTP/1.1 200 OK\r\nContent-Length: 3\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n0\r\n\r\n"},
            {"other encoding", "!HTTP/1.1 200 OK\r\nTransfer-Encoding: gzip\r\n\r\nhello"},
            {"spaces", "!HTTP/1.1 200 OK\r\nA:   b c  \r\nD:\te\t\r\nContent-Length:  1 \r\n\r\nx"},
            {"only LF", "!HTTP/1.1 200 OK\nA: b\nContent-Length: 1\n\nx"},
            {"half a line", "!HTTP/1.1 20"},
            {"half an end", "!HTTP/1.1 200 OK\r\nA: b\r\n"},
            {"half a value", "!HTTP/1.1 200 OK\r\nA: b"},
            {"continue", "!HTTP/1.1 100 Continue\r\n\r\n" + ok("x")},
            {"hints", "!HTTP/1.1 103 Early Hints\r\nLink: a\r\n\r\n" + ok("x")},
            {"chunk size", "!HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\nfffffffff\r\nhello"},
            {"no end of chunk", "!HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello0\r\n\r\n"},
            {"half a chunk size", "!HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5"},
            {"negative length", "!HTTP/1.1 200 OK\r\nContent-Length: -5\r\n\r\nhello"},
        };
        for (String[] other : others) {
            server.put("/other", other[1]);
            all(other[0], to("/other"));
        }
    }

    private static void connections() throws IOException {
        server.numbers = true;
        HttpClient one = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
        server.put("/a", ok("a"));
        all("first", one, to("/a").build());
        all("second", one, to("/a").build());
        server.put("/a", ok("a", "Connection: close"));
        all("asks to close", one, to("/a").build());
        server.put("/a", ok("a"));
        all("a new one", one, to("/a").build());
        // The server closes after its answer. A request that then fails is sent once more.
        server.put("/a", "!" + ok("a"));
        all("closed", one, to("/a").build());
        all("after it", one, to("/a").build());
        server.put("/twice", "!", ok("twice"));
        all("no answer", one, to("/twice").build());
        server.put("/twice", "!", ok("twice"));
        all("no answer to POST", one, to("/twice").POST(BodyPublishers.ofString("x")).build());
        server.numbers = false;
        try (Server gone = new Server()) {
            gone.close();
            show("nobody there", () -> client.send(HttpRequest.newBuilder(URI.create(gone.at("/").replace("127.0.0.1", "localhost"))).build(), BodyHandlers.discarding()));
        }
        show("no such host", () -> client.send(HttpRequest.newBuilder(URI.create("http://no.such.host.invalid/")).build(), BodyHandlers.discarding()));
    }

    /** Waits for what is done by other threads. */
    static <T> T join(java.util.concurrent.CompletableFuture<T> future) throws Throwable {
        try {
            return future.join();
        } catch (CompletionException e) {
            throw e.getCause();
        }
    }

    public static void main(String[] args) throws Exception {
        server = new Server();
        client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
        requests();
        answers();
        connections();
        Builders.run();
        Follow.run();
        Flows.run();
        server.close();
    }
}
