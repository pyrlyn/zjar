package java.net.http;

import java.io.IOException;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import jdk.internal.net.http.HttpClientBuilderImpl;

public abstract class HttpClient {
    public enum Version {
        HTTP_1_1,
        HTTP_2
    }

    public enum Redirect {
        NEVER,
        ALWAYS,
        NORMAL
    }

    public interface Builder {
        public static final ProxySelector NO_PROXY = ProxySelector.of((InetSocketAddress) null);

        public Builder cookieHandler(CookieHandler cookieHandler);

        public Builder connectTimeout(Duration duration);

        public Builder sslContext(SSLContext sslContext);

        public Builder sslParameters(SSLParameters sslParameters);

        public Builder executor(Executor executor);

        public Builder followRedirects(Redirect policy);

        public Builder version(HttpClient.Version version);

        public Builder priority(int priority);

        public Builder proxy(ProxySelector proxySelector);

        public Builder authenticator(Authenticator authenticator);

        public HttpClient build();
    }

    protected HttpClient() {}

    public static HttpClient newHttpClient() {
        return newBuilder().build();
    }

    public static Builder newBuilder() {
        return new HttpClientBuilderImpl();
    }

    public abstract Optional<CookieHandler> cookieHandler();

    public abstract Optional<Duration> connectTimeout();

    public abstract Redirect followRedirects();

    public abstract Optional<ProxySelector> proxy();

    public abstract SSLContext sslContext();

    public abstract SSLParameters sslParameters();

    public abstract Optional<Authenticator> authenticator();

    public abstract HttpClient.Version version();

    public abstract Optional<Executor> executor();

    public abstract <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> responseBodyHandler) throws IOException, InterruptedException;

    public abstract <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest request, HttpResponse.BodyHandler<T> responseBodyHandler);

    public abstract <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest request, HttpResponse.BodyHandler<T> responseBodyHandler, HttpResponse.PushPromiseHandler<T> pushPromiseHandler);
}
