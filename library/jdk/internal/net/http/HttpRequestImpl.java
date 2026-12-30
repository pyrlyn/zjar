package jdk.internal.net.http;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

final class HttpRequestImpl extends HttpRequest {
    private final URI uri;
    private final String method;
    private final BodyPublisher body;
    private final HttpHeaders headers;
    private final boolean expectContinue;
    private final HttpClient.Version version;
    private final Duration limit;

    HttpRequestImpl(URI uri, String method, BodyPublisher body, HttpHeaders headers, boolean expectContinue, HttpClient.Version version, Duration limit) {
        this.uri = uri;
        this.method = method;
        this.body = body;
        this.headers = headers;
        this.expectContinue = expectContinue;
        this.version = version;
        this.limit = limit;
    }

    /** One of the program may answer in another way each time, or wrongly. */
    static HttpRequestImpl of(HttpRequest from) {
        if (from instanceof HttpRequestImpl its) return its;
        String method = Objects.requireNonNull(from.method());
        if (!HttpRequestBuilderImpl.token(method) || method.equals("CONNECT")) throw new IllegalArgumentException("illegal method \"" + method + "\"");
        HttpRequestBuilderImpl builder = new HttpRequestBuilderImpl().uri(from.uri());
        for (var entry : from.headers().map().entrySet()) for (String value : entry.getValue()) builder.header(entry.getKey(), value);
        return new HttpRequestImpl(from.uri(), method, from.bodyPublisher().orElse(null), from.headers(), from.expectContinue(), from.version().orElse(null), from.timeout().map(HttpClientBuilderImpl::positive).orElse(null));
    }

    /** The one after a redirection. */
    HttpRequestImpl to(URI uri, String method, HttpHeaders headers) {
        return new HttpRequestImpl(uri, method, method.equals(this.method) ? body : null, headers, expectContinue, version, limit);
    }

    public Optional<BodyPublisher> bodyPublisher() {
        return Optional.ofNullable(body);
    }

    public String method() {
        return method;
    }

    public Optional<Duration> timeout() {
        return Optional.ofNullable(limit);
    }

    public boolean expectContinue() {
        return expectContinue;
    }

    public URI uri() {
        return uri;
    }

    public Optional<HttpClient.Version> version() {
        return Optional.ofNullable(version);
    }

    public HttpHeaders headers() {
        return headers;
    }

    @Override
    public String toString() {
        return uri + " " + method;
    }
}
