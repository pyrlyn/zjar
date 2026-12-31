package jdk.internal.net.http;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

public final class HttpRequestBuilderImpl implements HttpRequest.Builder {
    private final Map<String, List<String>> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private URI uri;
    private String method = "GET";
    private HttpRequest.BodyPublisher body;
    private boolean expectContinue;
    private HttpClient.Version version;
    private Duration limit;

    public HttpRequestBuilderImpl uri(URI uri) {
        Objects.requireNonNull(uri, "uri must be non-null");
        String scheme = uri.getScheme();
        if (scheme == null) throw new IllegalArgumentException("URI with undefined scheme");
        if (!scheme.equalsIgnoreCase("https") && !scheme.equalsIgnoreCase("http")) throw new IllegalArgumentException("invalid URI scheme " + scheme.toLowerCase(java.util.Locale.US));
        if (uri.getHost() == null) throw new IllegalArgumentException("unsupported URI " + uri);
        this.uri = uri;
        return this;
    }

    public HttpRequestBuilderImpl expectContinue(boolean enable) {
        expectContinue = enable;
        return this;
    }

    public HttpRequestBuilderImpl version(HttpClient.Version version) {
        this.version = Objects.requireNonNull(version);
        return this;
    }

    static boolean token(String name) {
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (!(c >= '0' && c <= '9' || c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || "!#$%&'*+-.^_`|~".indexOf(c) >= 0)) return false;
        }
        return !name.isEmpty();
    }

    private static void check(String name, String value) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(value, "value");
        if (!token(name)) throw new IllegalArgumentException("invalid header name: \"" + name + "\"");
        for (String other : new String[] {"connection", "content-length", "expect", "host", "upgrade"}) {
            if (name.equalsIgnoreCase(other)) throw new IllegalArgumentException("restricted header name: \"" + name + "\"");
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c != '\t' && (c < 32 || c == 127 || c > 255)) throw new IllegalArgumentException("invalid header value: \"" + value + "\"");
        }
    }

    public HttpRequestBuilderImpl header(String name, String value) {
        check(name, value);
        headers.computeIfAbsent(name, key -> new ArrayList<>()).add(value);
        return this;
    }

    public HttpRequestBuilderImpl headers(String... headers) {
        Objects.requireNonNull(headers);
        if (headers.length == 0 || headers.length % 2 != 0) throw new IllegalArgumentException("wrong number, " + headers.length + ", of parameters");
        for (int i = 0; i < headers.length; i += 2) header(headers[i], headers[i + 1]);
        return this;
    }

    public HttpRequestBuilderImpl timeout(Duration duration) {
        limit = HttpClientBuilderImpl.positive(duration);
        return this;
    }

    public HttpRequestBuilderImpl setHeader(String name, String value) {
        check(name, value);
        List<String> values = new ArrayList<>();
        values.add(value);
        headers.put(name, values);
        return this;
    }

    private HttpRequestBuilderImpl does(String method, HttpRequest.BodyPublisher body) {
        this.method = method;
        this.body = body;
        return this;
    }

    public HttpRequestBuilderImpl GET() {
        return does("GET", null);
    }

    public HttpRequestBuilderImpl POST(HttpRequest.BodyPublisher bodyPublisher) {
        return does("POST", Objects.requireNonNull(bodyPublisher));
    }

    public HttpRequestBuilderImpl PUT(HttpRequest.BodyPublisher bodyPublisher) {
        return does("PUT", Objects.requireNonNull(bodyPublisher));
    }

    public HttpRequestBuilderImpl DELETE() {
        return does("DELETE", null);
    }

    public HttpRequestBuilderImpl method(String method, HttpRequest.BodyPublisher bodyPublisher) {
        Objects.requireNonNull(method);
        if (method.isEmpty()) throw new IllegalArgumentException("illegal method <empty string>");
        if (method.equals("CONNECT")) throw new IllegalArgumentException("method CONNECT is not supported");
        if (!token(method)) throw new IllegalArgumentException("illegal method \"" + method.replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\"");
        return does(method, Objects.requireNonNull(bodyPublisher));
    }

    public HttpRequest build() {
        if (uri == null) throw new IllegalStateException("uri is null");
        return new HttpRequestImpl(uri, method, body, HttpHeaders.of(headers, (name, value) -> true), expectContinue, version, limit);
    }

    public HttpRequestBuilderImpl copy() {
        HttpRequestBuilderImpl other = new HttpRequestBuilderImpl();
        other.uri = uri;
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) other.headers.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        other.method = method;
        other.body = body;
        other.expectContinue = expectContinue;
        other.version = version;
        other.limit = limit;
        return other;
    }
}
