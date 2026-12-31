package java.net.http;

import java.io.InputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Flow;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import javax.net.ssl.SSLSession;
import jdk.internal.net.http.Downloads;
import jdk.internal.net.http.ResponseSubscribers;

public interface HttpResponse<T> {
    public int statusCode();

    public HttpRequest request();

    public Optional<HttpResponse<T>> previousResponse();

    public HttpHeaders headers();

    public T body();

    public Optional<SSLSession> sslSession();

    public URI uri();

    public HttpClient.Version version();

    public interface ResponseInfo {
        public int statusCode();

        public HttpHeaders headers();

        public HttpClient.Version version();
    }

    @FunctionalInterface
    public interface BodyHandler<T> {
        public BodySubscriber<T> apply(ResponseInfo responseInfo);
    }

    public static class BodyHandlers {
        private BodyHandlers() {}

        public static BodyHandler<Void> fromSubscriber(Flow.Subscriber<? super List<ByteBuffer>> subscriber) {
            if (subscriber == null) throw new NullPointerException();
            return info -> BodySubscribers.fromSubscriber(subscriber);
        }

        public static <S extends Flow.Subscriber<? super List<ByteBuffer>>, T> BodyHandler<T> fromSubscriber(S subscriber, Function<? super S, ? extends T> finisher) {
            if (subscriber == null || finisher == null) throw new NullPointerException();
            return info -> BodySubscribers.fromSubscriber(subscriber, finisher);
        }

        public static BodyHandler<Void> fromLineSubscriber(Flow.Subscriber<? super String> subscriber) {
            if (subscriber == null) throw new NullPointerException();
            return info -> BodySubscribers.fromLineSubscriber(subscriber, its -> null, Downloads.charset(info.headers()), null);
        }

        public static <S extends Flow.Subscriber<? super String>, T> BodyHandler<T> fromLineSubscriber(S subscriber, Function<? super S, ? extends T> finisher, String lineSeparator) {
            if (subscriber == null || finisher == null) throw new NullPointerException();
            if (lineSeparator != null && lineSeparator.isEmpty()) throw new IllegalArgumentException("empty line separator");
            return info -> BodySubscribers.fromLineSubscriber(subscriber, finisher, Downloads.charset(info.headers()), lineSeparator);
        }

        public static BodyHandler<Void> discarding() {
            return info -> BodySubscribers.discarding();
        }

        public static <U> BodyHandler<U> replacing(U value) {
            return info -> BodySubscribers.replacing(value);
        }

        public static BodyHandler<String> ofString(Charset charset) {
            if (charset == null) throw new NullPointerException();
            return info -> BodySubscribers.ofString(charset);
        }

        public static BodyHandler<Path> ofFile(Path file, OpenOption... openOptions) {
            if (file == null) throw new NullPointerException();
            List<OpenOption> options = Downloads.options(openOptions);
            return info -> ResponseSubscribers.toFile(file, options);
        }

        public static BodyHandler<Path> ofFile(Path file) {
            return ofFile(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        }

        public static BodyHandler<Path> ofFileDownload(Path directory, OpenOption... openOptions) {
            if (directory == null) throw new NullPointerException();
            List<OpenOption> options = Downloads.options(openOptions);
            Downloads.check(directory);
            return info -> ResponseSubscribers.toFile(Downloads.place(directory, info), options);
        }

        public static BodyHandler<InputStream> ofInputStream() {
            return info -> BodySubscribers.ofInputStream();
        }

        public static BodyHandler<Stream<String>> ofLines() {
            return info -> BodySubscribers.ofLines(Downloads.charset(info.headers()));
        }

        public static BodyHandler<Void> ofByteArrayConsumer(Consumer<Optional<byte[]>> consumer) {
            if (consumer == null) throw new NullPointerException();
            return info -> BodySubscribers.ofByteArrayConsumer(consumer);
        }

        public static BodyHandler<byte[]> ofByteArray() {
            return info -> BodySubscribers.ofByteArray();
        }

        public static BodyHandler<String> ofString() {
            return info -> BodySubscribers.ofString(Downloads.charset(info.headers()));
        }

        public static BodyHandler<Flow.Publisher<List<ByteBuffer>>> ofPublisher() {
            return info -> BodySubscribers.ofPublisher();
        }

        public static <T> BodyHandler<T> buffering(BodyHandler<T> downstreamHandler, int bufferSize) {
            if (downstreamHandler == null) throw new NullPointerException();
            if (bufferSize <= 0) throw new IllegalArgumentException("must be greater than 0");
            return info -> BodySubscribers.buffering(downstreamHandler.apply(info), bufferSize);
        }
    }

    public interface PushPromiseHandler<T> {
        public void applyPushPromise(HttpRequest initiatingRequest, HttpRequest pushPromiseRequest, Function<HttpResponse.BodyHandler<T>, CompletableFuture<HttpResponse<T>>> acceptor);

        public static <T> PushPromiseHandler<T> of(Function<HttpRequest, BodyHandler<T>> pushPromiseHandler, ConcurrentMap<HttpRequest, CompletableFuture<HttpResponse<T>>> pushPromisesMap) {
            return (request, promised, acceptor) -> {
                if (request.uri().getHost().equalsIgnoreCase(promised.uri().getHost())) pushPromisesMap.put(promised, acceptor.apply(pushPromiseHandler.apply(promised)));
            };
        }
    }

    public interface BodySubscriber<T> extends Flow.Subscriber<List<ByteBuffer>> {
        public CompletionStage<T> getBody();
    }

    public static class BodySubscribers {
        private BodySubscribers() {}

        public static BodySubscriber<Void> fromSubscriber(Flow.Subscriber<? super List<ByteBuffer>> subscriber) {
            return fromSubscriber(subscriber, its -> null);
        }

        public static <S extends Flow.Subscriber<? super List<ByteBuffer>>, T> BodySubscriber<T> fromSubscriber(S subscriber, Function<? super S, ? extends T> finisher) {
            return ResponseSubscribers.of(subscriber, finisher);
        }

        public static BodySubscriber<Void> fromLineSubscriber(Flow.Subscriber<? super String> subscriber) {
            return fromLineSubscriber(subscriber, its -> null, java.nio.charset.StandardCharsets.UTF_8, null);
        }

        public static <S extends Flow.Subscriber<? super String>, T> BodySubscriber<T> fromLineSubscriber(S subscriber, Function<? super S, ? extends T> finisher, Charset charset, String lineSeparator) {
            return ResponseSubscribers.lines(subscriber, finisher, charset, lineSeparator);
        }

        public static BodySubscriber<String> ofString(Charset charset) {
            if (charset == null) throw new NullPointerException();
            return ResponseSubscribers.all(bytes -> new String(bytes, charset));
        }

        public static BodySubscriber<byte[]> ofByteArray() {
            return ResponseSubscribers.all(Function.identity());
        }

        public static BodySubscriber<Path> ofFile(Path file, OpenOption... openOptions) {
            if (file == null) throw new NullPointerException();
            return ResponseSubscribers.toFile(file, Downloads.options(openOptions));
        }

        public static BodySubscriber<Path> ofFile(Path file) {
            return ofFile(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        }

        public static BodySubscriber<Void> ofByteArrayConsumer(Consumer<Optional<byte[]>> consumer) {
            return ResponseSubscribers.each(consumer);
        }

        public static BodySubscriber<InputStream> ofInputStream() {
            return ResponseSubscribers.stream();
        }

        public static BodySubscriber<Stream<String>> ofLines(Charset charset) {
            return ResponseSubscribers.lines(charset);
        }

        public static BodySubscriber<Flow.Publisher<List<ByteBuffer>>> ofPublisher() {
            return ResponseSubscribers.publisher();
        }

        public static <U> BodySubscriber<U> replacing(U value) {
            return ResponseSubscribers.nothing(value);
        }

        public static BodySubscriber<Void> discarding() {
            return ResponseSubscribers.nothing(null);
        }

        public static <T> BodySubscriber<T> buffering(BodySubscriber<T> downstream, int bufferSize) {
            if (bufferSize <= 0) throw new IllegalArgumentException("must be greater than 0");
            return ResponseSubscribers.buffering(downstream, bufferSize);
        }

        public static <T, U> BodySubscriber<U> mapping(BodySubscriber<T> upstream, Function<? super T, ? extends U> mapper) {
            return ResponseSubscribers.mapping(upstream, mapper);
        }
    }
}
