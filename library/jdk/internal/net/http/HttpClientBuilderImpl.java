package jdk.internal.net.http;

import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Executor;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;

public final class HttpClientBuilderImpl implements HttpClient.Builder {
    CookieHandler cookies;
    Duration limit;
    SSLContext context;
    SSLParameters parameters;
    Executor executor;
    HttpClient.Redirect policy = HttpClient.Redirect.NEVER;
    HttpClient.Version version = HttpClient.Version.HTTP_2;
    ProxySelector proxy;
    Authenticator authenticator;

    public HttpClientBuilderImpl cookieHandler(CookieHandler cookieHandler) {
        cookies = Objects.requireNonNull(cookieHandler);
        return this;
    }

    public HttpClientBuilderImpl connectTimeout(Duration duration) {
        limit = positive(duration);
        return this;
    }

    static Duration positive(Duration duration) {
        Objects.requireNonNull(duration);
        if (duration.isNegative() || duration.isZero()) throw new IllegalArgumentException("Invalid duration: " + duration);
        return duration;
    }

    public HttpClientBuilderImpl sslContext(SSLContext sslContext) {
        context = Objects.requireNonNull(sslContext);
        return this;
    }

    public HttpClientBuilderImpl sslParameters(SSLParameters sslParameters) {
        parameters = Secure.copy(Objects.requireNonNull(sslParameters));
        return this;
    }

    public HttpClientBuilderImpl executor(Executor executor) {
        this.executor = Objects.requireNonNull(executor);
        return this;
    }

    public HttpClientBuilderImpl followRedirects(HttpClient.Redirect policy) {
        this.policy = Objects.requireNonNull(policy);
        return this;
    }

    public HttpClientBuilderImpl version(HttpClient.Version version) {
        this.version = Objects.requireNonNull(version);
        return this;
    }

    /** It is for HTTP/2 only. */
    public HttpClientBuilderImpl priority(int priority) {
        if (priority < 1 || priority > 256) throw new IllegalArgumentException("priority must be between 1 and 256");
        return this;
    }

    public HttpClientBuilderImpl proxy(ProxySelector proxySelector) {
        proxy = Objects.requireNonNull(proxySelector);
        return this;
    }

    public HttpClientBuilderImpl authenticator(Authenticator authenticator) {
        this.authenticator = Objects.requireNonNull(authenticator);
        return this;
    }

    public HttpClient build() {
        return new HttpClientFacade(this);
    }
}
