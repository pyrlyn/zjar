package com.example;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandler;
import java.net.http.HttpResponse.BodyHandlers;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.http.HttpResponse.BodySubscribers;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Flow;
import java.util.stream.Collectors;

/** What gives the body of a request and what takes that of an answer. */
final class Flows {
    private Flows() {}

    /** Asks for one more each time and writes down what comes. */
    private static final class Notes<T> implements Flow.Subscriber<T> {
        private final StringBuilder all = new StringBuilder();
        private Flow.Subscription subscription;
        private final int most;
        private int count;

        Notes(int most) {
            this.most = most;
        }

        public synchronized void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            all.append("begin ");
            subscription.request(1);
        }

        public synchronized void onNext(T item) {
            all.append(text(item)).append(' ');
            if (++count == most) {
                subscription.cancel();
                subscription = null;
            } else {
                subscription.request(1);
            }
        }

        public synchronized void onError(Throwable throwable) {
            all.append(Main.problem(throwable));
            subscription = null;
            notifyAll();
        }

        public synchronized void onComplete() {
            all.append("end");
            subscription = null;
            notifyAll();
        }

        private static String text(Object item) {
            if (item instanceof ByteBuffer) {
                ByteBuffer bytes = (ByteBuffer) item;
                return bytes.remaining() + (bytes.remaining() < 20 ? "=" + StandardCharsets.UTF_8.decode(bytes.duplicate()) : "");
            }
            if (item instanceof List) return ((List<?>) item).stream().map(Notes::text).collect(Collectors.joining(",", "[", "]"));
            return "<" + item + ">";
        }

        synchronized String all() {
            return all.toString();
        }
    }

    /** Gives some buffers, or fails after them. */
    private static final class Gives implements Flow.Publisher<ByteBuffer> {
        private final List<String> all;
        private final Throwable end;

        Gives(Throwable end, String... all) {
            this.all = List.of(all);
            this.end = end;
        }

        private static final class Turn implements Flow.Subscription {
            private Flow.Subscriber<? super ByteBuffer> subscriber;
            private final List<String> all;
            private final Throwable end;
            private int at;

            Turn(Flow.Subscriber<? super ByteBuffer> subscriber, List<String> all, Throwable end) {
                this.subscriber = subscriber;
                this.all = all;
                this.end = end;
            }

            public void request(long n) {
                if (subscriber == null) return;
                Flow.Subscriber<? super ByteBuffer> to = subscriber;
                if (at < all.size()) {
                    to.onNext(ByteBuffer.wrap(all.get(at++).getBytes(StandardCharsets.UTF_8)));
                    return;
                }
                subscriber = null;
                if (end == null) {
                    to.onComplete();
                } else {
                    to.onError(end);
                }
            }

            public void cancel() {
                subscriber = null;
            }
        }

        public void subscribe(Flow.Subscriber<? super ByteBuffer> subscriber) {
            subscriber.onSubscribe(new Turn(subscriber, all, end));
        }
    }

    private static final class Told implements HttpResponse.ResponseInfo {
        public int statusCode() {
            return 200;
        }

        public HttpHeaders headers() {
            return HttpHeaders.of(Map.of("Content-Type", List.of("text/plain; charset=ISO-8859-1"), "Content-Disposition", List.of("attachment; filename=\"told.txt\"")), (name, value) -> true);
        }

        public HttpClient.Version version() {
            return HttpClient.Version.HTTP_1_1;
        }
    }

    private static final class Nothing implements Flow.Subscription {
        public void request(long n) {
            System.out.println("  asked for " + n);
        }

        public void cancel() {
            System.out.println("  cancelled");
        }
    }

    private static <T> Object fed(BodySubscriber<T> to, String... parts) throws Throwable {
        to.onSubscribe(new Nothing());
        for (String part : parts) to.onNext(List.of(ByteBuffer.wrap(part.getBytes(StandardCharsets.UTF_8))));
        to.onComplete();
        Object result = Main.join(to.getBody().toCompletableFuture());
        return result instanceof byte[] ? "bytes " + new String((byte[]) result, StandardCharsets.UTF_8) : result;
    }

    private static <T> HttpResponse<T> send(String path, BodyHandler<T> handler) throws IOException, InterruptedException {
        return Main.client.send(Main.to(path).build(), handler);
    }

    private static void show(String what, ThrowingWork work) {
        Main.show(what, () -> {
            try {
                return work.run();
            } catch (Exception | Error e) {
                throw e;
            } catch (Throwable e) {
                throw new AssertionError(e);
            }
        });
    }

    interface ThrowingWork {
        Object run() throws Throwable;
    }

    static void run() throws Exception {
        Path directory = Files.createTempDirectory("http-client");
        try {
            publishers(directory);
            bodies();
            handlers(directory);
            subscribers(directory);
            async();
        } finally {
            try (var all = Files.list(directory)) {
                for (Path one : all.collect(Collectors.toList())) Files.delete(one);
            }
            Files.delete(directory);
        }
    }

    private static String notes(BodyPublisher from, int most) {
        Notes<ByteBuffer> notes = new Notes<>(most);
        from.subscribe(notes);
        return from.contentLength() + " " + notes.all();
    }

    private static void publishers(Path directory) throws IOException {
        System.out.println("== publishers");
        Path file = directory.resolve("some.txt");
        Files.writeString(file, "of a file");
        show("text", () -> notes(BodyPublishers.ofString("text"), 9));
        show("no text", () -> notes(BodyPublishers.ofString(""), 9));
        show("nothing", () -> notes(BodyPublishers.noBody(), 9));
        show("long", () -> notes(BodyPublishers.ofByteArray(new byte[40_000]), 9));
        show("cancelled", () -> notes(BodyPublishers.ofByteArray(new byte[40_000]), 1));
        show("part", () -> notes(BodyPublishers.ofByteArray("abcdef".getBytes(), 2, 3), 9));
        show("wrong part", () -> BodyPublishers.ofByteArray(new byte[3], 2, 3));
        show("arrays", () -> notes(BodyPublishers.ofByteArrays(List.of("ab".getBytes(), new byte[0], "c".getBytes())), 9));
        show("file", () -> notes(BodyPublishers.ofFile(file), 9));
        show("no file", () -> {
            try {
                return BodyPublishers.ofFile(directory.resolve("none"));
            } catch (IOException e) {
                return e.getClass() + " " + e.getMessage().replace(directory.toString(), "DIR");
            }
        });
        show("stream", () -> notes(BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(new byte[20_000])), 9));
        show("no stream", () -> notes(BodyPublishers.ofInputStream(() -> null), 9));
        show("broken stream", () -> notes(BodyPublishers.ofInputStream(() -> new InputStream() {
            public int read() throws IOException {
                throw new IOException("broken");
            }
        }), 9));
        show("own", () -> notes(BodyPublishers.fromPublisher(new Gives(null, "a", "b")), 9));
        show("own with length", () -> notes(BodyPublishers.fromPublisher(new Gives(null, "a", "b"), 5), 9));
        show("own with no length", () -> BodyPublishers.fromPublisher(new Gives(null, "a", "b"), 0));
        show("concat", () -> notes(BodyPublishers.concat(BodyPublishers.ofString("a"), BodyPublishers.noBody(), BodyPublishers.ofString("b")), 9));
        show("concat of nothing", () -> notes(BodyPublishers.concat(), 9));
        show("concat of one", () -> notes(BodyPublishers.concat(BodyPublishers.ofString("a")), 9));
        show("null", () -> BodyPublishers.ofString(null));
    }

    private static void bodies() {
        System.out.println("== bodies of requests");
        Main.server.put("/", Main.ok("hello"));
        Main.all("own", Main.to("/").POST(BodyPublishers.fromPublisher(new Gives(null, "a", "bc"))));
        Main.all("own with length", Main.to("/").POST(BodyPublishers.fromPublisher(new Gives(null, "a", "b"), 2)));
        Main.all("too many", Main.to("/").POST(BodyPublishers.fromPublisher(new Gives(null, "abc", "b"), 2)));
        Main.all("too few", Main.to("/").POST(BodyPublishers.fromPublisher(new Gives(null, "a"), 2)));
        Main.all("fails", Main.to("/").POST(BodyPublishers.fromPublisher(new Gives(new IOException("own")), 2)));
        Main.all("fails unchecked", Main.to("/").POST(BodyPublishers.fromPublisher(new Gives(new IllegalStateException("own"), "a"))));
        Main.all("no stream", Main.to("/").POST(BodyPublishers.ofInputStream(() -> null)));
        Main.all("GET with a body", Main.to("/").method("GET", BodyPublishers.ofString("a")));
    }

    private static void handlers(Path directory) throws IOException {
        System.out.println("== handlers");
        Server server = Main.server;
        server.put("/lines", Main.ok("one\r\ntwo\n\nfour\rfive\n", "Content-Type: text/plain; charset=utf-8", "Content-Disposition: attachment; filename=\"down.txt\""));
        String s = "s\u00f6me";
        server.put("/latin", Main.ok(s, "Content-Type: text/plain; charset=ISO-8859-1"));
        server.put("/strange", Main.ok(s, "Content-Type: text/plain; charset=none-such"));
        server.put("/large", "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n" + ("4000\r\n" + "x".repeat(0x4000) + "\r\n").repeat(10) + "0\r\n\r\n");
        show("text", () -> send("/lines", BodyHandlers.ofString()).body().length());
        show("latin", () -> send("/latin", BodyHandlers.ofString()).body());
        show("strange", () -> send("/strange", BodyHandlers.ofString()).body());
        show("as told", () -> send("/latin", BodyHandlers.ofString(StandardCharsets.US_ASCII)).body());
        show("bytes", () -> send("/latin", BodyHandlers.ofByteArray()).body().length);
        show("large", () -> send("/large", BodyHandlers.ofByteArray()).body().length);
        show("nothing", () -> send("/large", BodyHandlers.discarding()).body());
        show("another", () -> send("/large", BodyHandlers.replacing("this")).body());
        show("lines", () -> send("/lines", BodyHandlers.ofLines()).body().collect(Collectors.toList()));
        show("stream", () -> {
            try (InputStream in = send("/large", BodyHandlers.ofInputStream()).body()) {
                int count = in.read() == 'x' ? 1 : 0;
                return count + in.readNBytes(1000).length + " " + (count + in.readAllBytes().length);
            }
        });
        show("reader", () -> new BufferedReader(new InputStreamReader(send("/lines", BodyHandlers.ofInputStream()).body())).readLine());
        show("closed stream", () -> {
            InputStream in = send("/large", BodyHandlers.ofInputStream()).body();
            in.read();
            in.close();
            return "closed";
        });
        server.put("/short", "!HTTP/1.1 200 OK\r\nContent-Length: 10\r\n\r\nhello");
        show("short stream", () -> {
            InputStream in = send("/short", BodyHandlers.ofInputStream()).body();
            StringBuilder all = new StringBuilder();
            try {
                for (int b; (b = in.read()) >= 0; ) all.append((char) b);
            } catch (IOException e) {
                all.append(' ').append(Main.problem(e));
            }
            return all;
        });
        Path file = directory.resolve("some.txt");
        show("file", () -> send("/lines", BodyHandlers.ofFile(file)).body().getFileName() + " " + Files.size(file));
        show("more of a file", () -> send("/lines", BodyHandlers.ofFile(file, StandardOpenOption.APPEND)).body().getFileName() + " " + Files.size(file));
        show("new file", () -> {
            try {
                return send("/lines", BodyHandlers.ofFile(file, StandardOpenOption.CREATE_NEW)).body();
            } catch (IOException e) {
                return Main.problem(e).replace(directory.toString(), "DIR");
            }
        });
        show("download", () -> send("/lines", BodyHandlers.ofFileDownload(directory, StandardOpenOption.CREATE, StandardOpenOption.WRITE)).body().getFileName() + " " + Files.size(directory.resolve("down.txt")));
        for (String field : new String[] {"", "attachment", "attachment; filename=\"\"", "attachment; filename=plain.txt", "attachment; filename=\"a/b.txt\"", "attachment; filename=\"a\\\\c.txt\"", "attachment; filename=\"..\"", "inline; filename=\"a\"", "attachment; filename=\"a\\\"b\"", "attachment; filename=a b", "ATTACHMENT; size=1; FileName=\"up.txt\""}) {
            server.put("/down", Main.ok("x", "Content-Disposition: " + field));
            show("download " + field, () -> {
                try {
                    return send("/down", BodyHandlers.ofFileDownload(directory, StandardOpenOption.CREATE, StandardOpenOption.WRITE)).body().getFileName();
                } catch (IOException e) {
                    return Main.problem(e).replace(directory.toString(), "DIR");
                }
            });
        }
        server.put("/down", Main.ok("x"));
        show("download without a name", () -> send("/down", BodyHandlers.ofFileDownload(directory, StandardOpenOption.CREATE, StandardOpenOption.WRITE)));
        show("no directory", () -> BodyHandlers.ofFileDownload(Path.of("no/such/directory"), StandardOpenOption.WRITE));
        show("read option", () -> BodyHandlers.ofFile(file, StandardOpenOption.READ));
        show("own", () -> {
            Notes<List<ByteBuffer>> notes = new Notes<>(-1);
            return send("/lines", BodyHandlers.fromSubscriber(notes)).body() + " " + notes.all().startsWith("begin [") + notes.all().endsWith(" end");
        });
        show("own with a result", () -> send("/none", BodyHandlers.fromSubscriber(new Notes<>(-1), Notes::all)).body());
        show("own lines", () -> send("/lines", BodyHandlers.fromLineSubscriber(new Notes<>(-1), Notes::all, null)).body());
        show("own lines of our own", () -> send("/lines", BodyHandlers.fromLineSubscriber(new Notes<>(-1), Notes::all, "\n")).body());
        show("consumer", () -> {
            StringBuilder all = new StringBuilder();
            send("/none", BodyHandlers.ofByteArrayConsumer(part -> all.append(part.map(String::new).orElse("end"))));
            return all;
        });
        show("publisher", () -> {
            Notes<List<ByteBuffer>> notes = new Notes<>(-1);
            Flow.Publisher<List<ByteBuffer>> publisher = send("/none", BodyHandlers.ofPublisher()).body();
            publisher.subscribe(notes);
            synchronized (notes) {
                while (!notes.all().endsWith("end")) notes.wait();
            }
            Notes<List<ByteBuffer>> second = new Notes<>(-1);
            publisher.subscribe(second);
            return notes.all() + " " + second.all();
        });
        show("buffering", () -> {
            Notes<List<ByteBuffer>> notes = new Notes<>(-1);
            send("/large", BodyHandlers.buffering(BodyHandlers.fromSubscriber(notes), 50_000));
            return notes.all().replaceAll("[0-9]+", "n").length() > 0;
        });
        show("handler", () -> send("/lines", info -> BodySubscribers.replacing(info.statusCode() + " " + info.version() + " " + info.headers().firstValue("content-type"))).body());
        show("mapping", () -> send("/latin", info -> BodySubscribers.mapping(BodySubscribers.ofByteArray(), all -> all.length)).body());
        show("handler that fails", () -> send("/lines", info -> {
            throw new IllegalStateException("handler");
        }));
        show("mapping that fails", () -> send("/latin", info -> BodySubscribers.mapping(BodySubscribers.ofByteArray(), all -> {
            throw new IllegalStateException("mapping");
        })));
        show("after all", () -> send("/none", BodyHandlers.ofString()));
        server.log();
    }

    private static void subscribers(Path directory) {
        System.out.println("== subscribers");
        show("text", () -> fed(BodySubscribers.ofString(StandardCharsets.UTF_8), "a", "", "\u00e4"));
        show("bytes", () -> fed(BodySubscribers.ofByteArray(), "a", "b"));
        show("nothing", () -> fed(BodySubscribers.discarding(), "a", "b"));
        show("another", () -> fed(BodySubscribers.replacing(5), "a", "b"));
        show("file", () -> ((Path) fed(BodySubscribers.ofFile(directory.resolve("fed")), "a", "b")).getFileName() + " " + Files.readString(directory.resolve("fed")));
        show("mapping", () -> fed(BodySubscribers.mapping(BodySubscribers.ofString(StandardCharsets.UTF_8), String::length), "a", "bc"));
        show("consumer", () -> fed(BodySubscribers.ofByteArrayConsumer(part -> System.out.println("  " + part.map(String::new))), "a", "bc"));
        show("lines", () -> fed(BodySubscribers.fromLineSubscriber(new Notes<String>(-1), Notes::all, StandardCharsets.UTF_8, null), "a\r", "\nb", "c\n", "\n\u00e4"));
        show("lines with own ends", () -> fed(BodySubscribers.fromLineSubscriber(new Notes<String>(-1), Notes::all, StandardCharsets.UTF_8, "--"), "a-", "-b", "-c--", "d"));
        show("own", () -> fed(BodySubscribers.fromSubscriber(new Notes<>(-1), Notes::all), "a", "bc"));
        show("own for nothing", () -> fed(BodySubscribers.fromSubscriber(new Notes<>(-1)), "a", "bc"));
        show("buffering", () -> {
            Notes<List<ByteBuffer>> notes = new Notes<>(-1);
            BodySubscriber<String> to = BodySubscribers.buffering(BodySubscribers.fromSubscriber(notes, Notes::all), 3);
            to.onSubscribe(new Flow.Subscription() {
                public void request(long n) {}

                public void cancel() {}
            });
            for (String part : new String[] {"a", "bc", "defgh", "i"}) to.onNext(List.of(ByteBuffer.wrap(part.getBytes())));
            to.onComplete();
            return Main.join(to.getBody().toCompletableFuture());
        });
        show("no buffer", () -> BodySubscribers.buffering(BodySubscribers.discarding(), 0));
        show("two begins", () -> {
            BodySubscriber<byte[]> one = BodySubscribers.ofByteArray();
            one.onSubscribe(new Nothing());
            one.onSubscribe(new Nothing());
            return "done";
        });
        show("error", () -> {
            BodySubscriber<byte[]> one = BodySubscribers.ofByteArray();
            one.onSubscribe(new Nothing());
            one.onError(new IOException("told"));
            return Main.join(one.getBody().toCompletableFuture());
        });
        show("told by the type", () -> fed(BodyHandlers.ofString().apply(new Told()), "\u00e4").toString().length());
        show("told by the disposition", () -> {
            BodySubscriber<Path> one = BodyHandlers.ofFileDownload(directory, StandardOpenOption.CREATE, StandardOpenOption.WRITE).apply(new Told());
            return ((Path) fed(one, "x")).getFileName();
        });
    }

    private static void async() throws Exception {
        System.out.println("== async");
        Server server = Main.server;
        server.put("/slow", "~" + Main.ok("slow"));
        List<CompletableFuture<String>> all = new ArrayList<>();
        for (int i = 0; i < 20; i++) all.add(Main.client.sendAsync(Main.to("/slow").build(), BodyHandlers.ofString()).thenApply(HttpResponse::body));
        for (CompletableFuture<String> one : all) if (!one.join().equals("slow")) System.out.println("wrong");
        System.out.println("all came");
        show("no answer", () -> Main.join(Main.client.sendAsync(Main.to("/slow").timeout(java.time.Duration.ofMillis(50)).build(), BodyHandlers.ofString())));
        server.put("/bad", "!nonsense\r\n\r\n");
        show("bad answer", () -> Main.join(Main.client.sendAsync(Main.to("/bad").build(), BodyHandlers.ofString())));
        show("bad answer later", () -> Main.client.sendAsync(Main.to("/bad").build(), BodyHandlers.ofString()).handle((answer, e) -> answer + " " + Main.problem(e)).join());
        CompletableFuture<HttpResponse<String>> stopped = Main.client.sendAsync(Main.to("/slow").build(), BodyHandlers.ofString());
        System.out.println(stopped.cancel(true) + " " + stopped.isCancelled());
        ExecutorService executor = Executors.newSingleThreadExecutor(work -> new Thread(work, "mine"));
        try {
            HttpClient own = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).executor(executor).build();
            show("own executor", () -> own.send(Main.to("/slow").build(), info -> BodySubscribers.replacing(Thread.currentThread().getName())).body());
            CompletableFuture<HttpResponse<String>> first = own.sendAsync(Main.to("/slow").build(), BodyHandlers.ofString());
            CompletionStage<String> second = own.sendAsync(Main.to("/slow").build(), BodyHandlers.ofString()).thenCombine(first, (a, b) -> a.body() + b.body());
            System.out.println(second.toCompletableFuture().join());
        } finally {
            executor.shutdown();
        }
        show("shut down", () -> {
            HttpClient own = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).executor(executor).build();
            try {
                return own.send(Main.to("/none").build(), BodyHandlers.ofString()).statusCode();
            } catch (IOException e) {
                return e.getClass() + " from " + e.getCause().getClass();
            }
        });
        show("null request", () -> Main.client.send(null, BodyHandlers.ofString()));
        show("null handler", () -> Main.client.send(Main.to("/").build(), null));
        show("null request later", () -> Main.client.sendAsync(null, BodyHandlers.ofString()));
        server.log();
    }
}
