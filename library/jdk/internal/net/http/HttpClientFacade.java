package jdk.internal.net.http;

import java.io.IOException;
import java.net.Authenticator;
import java.net.ConnectException;
import java.net.CookieHandler;
import java.net.ProtocolException;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLParameters;

/** The only client there is. Each exchange has a thread of its own, which waits for the server. */
final class HttpClientFacade extends HttpClient {
    private static final AtomicLong ids = new AtomicLong();

    final long id = ids.incrementAndGet();
    final CookieHandler cookies;
    final Duration limit;
    final Secure secure;
    /** Where the code of the program runs, or null for the thread of the exchange. */
    final Executor executor;
    final Redirect policy;
    final ProxySelector proxies;
    final Authenticator authenticator;
    final Passwords passwords = new Passwords();
    private final ProxySelector proxy;
    private final Version version;
    private final Executor workers;

    HttpClientFacade(HttpClientBuilderImpl from) {
        cookies = from.cookies;
        limit = from.limit;
        executor = from.executor;
        policy = from.policy;
        version = from.version;
        proxy = from.proxy;
        proxies = proxy != null ? proxy : ProxySelector.getDefault();
        authenticator = from.authenticator;
        secure = new Secure(from.context != null ? from.context : usual(), from.parameters);
        String name = "HttpClient-" + id + "-Worker-";
        AtomicInteger count = new AtomicInteger();
        workers = Executors.newCachedThreadPool(work -> {
            Thread thread = new Thread(work, name + count.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        });
    }

    private static SSLContext usual() {
        try {
            return SSLContext.getDefault();
        } catch (NoSuchAlgorithmException e) {
            throw new InternalError(e);
        }
    }

    public Optional<CookieHandler> cookieHandler() {
        return Optional.ofNullable(cookies);
    }

    public Optional<Duration> connectTimeout() {
        return Optional.ofNullable(limit);
    }

    public Redirect followRedirects() {
        return policy;
    }

    public Optional<ProxySelector> proxy() {
        return Optional.ofNullable(proxy);
    }

    public SSLContext sslContext() {
        return secure.context;
    }

    public SSLParameters sslParameters() {
        return Secure.copy(secure.parameters);
    }

    public Optional<Authenticator> authenticator() {
        return Optional.ofNullable(authenticator);
    }

    public Version version() {
        return version;
    }

    public Optional<Executor> executor() {
        return Optional.ofNullable(executor);
    }

    /** For what must not wait for the thread of an exchange. */
    Executor threads() {
        return executor != null ? executor : workers;
    }

    private <T> Later<HttpResponse<T>> start(HttpRequest request, HttpResponse.BodyHandler<T> handler, boolean apart) {
        Objects.requireNonNull(request);
        Objects.requireNonNull(handler);
        Control control = new Control();
        Later<HttpResponse<T>> result = new Later<>(control);
        workers.execute(new Exchange<T>(this, HttpRequestImpl.of(request), handler, control, result, apart));
        return result;
    }

    public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> responseBodyHandler) throws IOException, InterruptedException {
        Later<HttpResponse<T>> result = start(request, responseBodyHandler, false);
        try {
            return result.get();
        } catch (InterruptedException e) {
            result.cancel(true);
            throw e;
        } catch (ExecutionException e) {
            Throwable why = e.getCause();
            String message = why.getMessage();
            // The trace of the caller is of more use than that of the thread that did it.
            if (why instanceof IllegalArgumentException) throw new IllegalArgumentException(message, why);
            if (why instanceof SecurityException) throw new SecurityException(message, why);
            throw with(why, why instanceof HttpConnectTimeoutException ? new HttpConnectTimeoutException(message)
                : why instanceof HttpTimeoutException ? new HttpTimeoutException(message)
                : why instanceof ConnectException ? new ConnectException(message)
                : why instanceof SSLHandshakeException ? new SSLHandshakeException(message)
                : why instanceof SSLException ? new SSLException(message)
                : why instanceof ProtocolException ? new ProtocolException(message)
                : new IOException(message));
        }
    }

    private static IOException with(Throwable cause, IOException e) {
        // Java gives the time that has passed no other cause.
        if (!(cause instanceof HttpTimeoutException) || cause instanceof HttpConnectTimeoutException) e.initCause(cause);
        return e;
    }

    public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest request, HttpResponse.BodyHandler<T> responseBodyHandler) {
        return start(request, responseBodyHandler, true);
    }

    /** No server can promise anything with HTTP/1.1. */
    public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest request, HttpResponse.BodyHandler<T> responseBodyHandler, HttpResponse.PushPromiseHandler<T> pushPromiseHandler) {
        return start(request, responseBodyHandler, true);
    }

    @Override
    public String toString() {
        return "jdk.internal.net.http.HttpClientImpl@" + Integer.toHexString(hashCode()) + "(" + id + ")";
    }
}
