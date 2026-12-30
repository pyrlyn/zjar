package java.net.http;

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Flow;
import java.util.function.BiPredicate;
import java.util.function.Supplier;
import jdk.internal.net.http.HttpRequestBuilderImpl;
import jdk.internal.net.http.RequestPublishers;

public abstract class HttpRequest {
    public interface Builder {
        public Builder uri(URI uri);

        public Builder expectContinue(boolean enable);

        public Builder version(HttpClient.Version version);

        public Builder header(String name, String value);

        public Builder headers(String... headers);

        public Builder timeout(Duration duration);

        public Builder setHeader(String name, String value);

        public Builder GET();

        public Builder POST(BodyPublisher bodyPublisher);

        public Builder PUT(BodyPublisher bodyPublisher);

        public Builder DELETE();

        public Builder method(String method, BodyPublisher bodyPublisher);

        public HttpRequest build();

        public Builder copy();
    }

    public interface BodyPublisher extends Flow.Publisher<ByteBuffer> {
        long contentLength();
    }

    public static class BodyPublishers {
        private BodyPublishers() {}

        public static BodyPublisher fromPublisher(Flow.Publisher<? extends ByteBuffer> publisher) {
            return RequestPublishers.of(publisher, -1);
        }

        public static BodyPublisher fromPublisher(Flow.Publisher<? extends ByteBuffer> publisher, long contentLength) {
            if (contentLength < 1) throw new IllegalArgumentException("non-positive contentLength: " + contentLength);
            return RequestPublishers.of(publisher, contentLength);
        }

        public static BodyPublisher ofString(String body) {
            return ofString(body, StandardCharsets.UTF_8);
        }

        public static BodyPublisher ofString(String content, Charset charset) {
            return ofByteArray(content.getBytes(charset));
        }

        public static BodyPublisher ofInputStream(Supplier<? extends InputStream> streamSupplier) {
            return RequestPublishers.of(streamSupplier);
        }

        public static BodyPublisher ofByteArray(byte[] buf) {
            return ofByteArray(buf, 0, buf.length);
        }

        public static BodyPublisher ofByteArray(byte[] buf, int offset, int length) {
            Objects.checkFromIndexSize(offset, length, buf.length);
            return RequestPublishers.of(buf, offset, length);
        }

        public static BodyPublisher ofFile(Path path) throws FileNotFoundException {
            return RequestPublishers.of(path);
        }

        public static BodyPublisher ofByteArrays(Iterable<byte[]> iter) {
            return RequestPublishers.of(iter);
        }

        public static BodyPublisher noBody() {
            return ofByteArray(new byte[0]);
        }

        public static BodyPublisher concat(BodyPublisher... publishers) {
            return RequestPublishers.of(List.of(publishers));
        }
    }

    protected HttpRequest() {}

    public static HttpRequest.Builder newBuilder(URI uri) {
        return new HttpRequestBuilderImpl().uri(uri);
    }

    public static Builder newBuilder(HttpRequest request, BiPredicate<String, String> filter) {
        Objects.requireNonNull(request);
        Objects.requireNonNull(filter);
        Builder builder = newBuilder(request.uri()).expectContinue(request.expectContinue());
        HttpHeaders headers = HttpHeaders.of(request.headers().map(), filter);
        for (Map.Entry<String, List<String>> entry : headers.map().entrySet()) for (String value : entry.getValue()) builder.header(entry.getKey(), value);
        if (request.version().isPresent()) builder.version(request.version().get());
        if (request.timeout().isPresent()) builder.timeout(request.timeout().get());
        String method = request.method();
        if (request.bodyPublisher().isPresent()) return builder.method(method, request.bodyPublisher().get());
        return switch (method) {
            case "GET" -> builder.GET();
            case "DELETE" -> builder.DELETE();
            default -> builder.method(method, BodyPublishers.noBody());
        };
    }

    public static HttpRequest.Builder newBuilder() {
        return new HttpRequestBuilderImpl();
    }

    public abstract Optional<BodyPublisher> bodyPublisher();

    public abstract String method();

    public abstract Optional<Duration> timeout();

    public abstract boolean expectContinue();

    public abstract URI uri();

    public abstract Optional<HttpClient.Version> version();

    public abstract HttpHeaders headers();

    @Override
    public final boolean equals(Object obj) {
        return obj instanceof HttpRequest its && method().equals(its.method()) && uri().equals(its.uri()) && headers().equals(its.headers());
    }

    public final int hashCode() {
        return method().hashCode() + uri().hashCode() + headers().hashCode();
    }
}
