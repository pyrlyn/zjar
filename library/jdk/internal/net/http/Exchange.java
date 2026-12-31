package jdk.internal.net.http;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.Authenticator;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.ProtocolException;
import java.net.Proxy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** One call of `send`: a request, and those that redirections and passwords make of it. It has a thread of its own. */
final class Exchange<T> implements Runnable {
    private static final int MOST_REDIRECTIONS = 4;
    private static final int MOST_QUESTIONS = 4;
    /** To read more of a body that nobody wants takes longer than a new connection. */
    private static final int SKIPPED = 1 << 16;

    private final HttpClientFacade client;
    private final HttpRequestImpl first;
    private final HttpResponse.BodyHandler<T> handler;
    private final Control control;
    private final Later<HttpResponse<T>> result;
    /** Whether what depends on the result must not run in this thread. */
    private final boolean apart;

    private Wire wire;
    private Wire.Body body;
    /** Whether the connection can be used once more after the body. */
    private boolean keeps;
    /** Whether the server has the request but has said nothing. */
    private boolean silent;
    /** The proxy of the request, or null. */
    private InetSocketAddress proxy;
    /** A proxy wants a password for a tunnel. Java does not give it one for `Basic`. */
    private boolean noTunnel;
    private int redirections;
    private int questions;
    /** What the program just said, for the server and for the proxy. */
    private String password;
    private String proxyPassword;

    Exchange(HttpClientFacade client, HttpRequestImpl first, HttpResponse.BodyHandler<T> handler, Control control, Later<HttpResponse<T>> result, boolean apart) {
        this.client = client;
        this.first = first;
        this.handler = handler;
        this.control = control;
        this.result = result;
        this.apart = apart;
    }

    public void run() {
        try {
            HttpRequestImpl request = first;
            HttpResponse<T> previous = null;
            for (;;) {
                Answer answer = answer(request);
                HttpRequestImpl next = next(request, answer);
                if (next == null) {
                    deliver(request, answer, previous);
                    return;
                }
                skip();
                previous = new HttpResponseImpl<T>(request, answer, previous, null);
                request = next;
            }
        } catch (Throwable e) {
            close();
            fail(control.reason(e));
        }
    }

    private void fail(Throwable e) {
        Throwable why = e;
        while ((why instanceof CompletionException || why instanceof ExecutionException) && why.getCause() != null) why = why.getCause();
        Throwable last = apart ? new CompletionException(why) : why;
        if (apart) {
            ForkJoinPool.commonPool().execute(() -> result.completeExceptionally(last));
        } else {
            result.completeExceptionally(last);
        }
    }

    private void complete(HttpResponse<T> response) {
        if (apart) {
            ForkJoinPool.commonPool().execute(() -> result.complete(response));
        } else {
            result.complete(response);
        }
    }

    /** Runs code of the program where it wants that. */
    private <R> R call(Callable<R> work) throws Throwable {
        if (client.executor == null) return work.call();
        FutureTask<R> task = new FutureTask<>(work);
        client.executor.execute(task);
        try {
            return task.get();
        } catch (ExecutionException e) {
            throw e.getCause();
        }
    }

    private void close() {
        if (wire != null) wire.close();
        wire = null;
    }

    /** After the end of the body. */
    private void finish() throws Throwable {
        control.on(null);
        if (keeps) {
            wire.release();
            wire = null;
        } else {
            close();
        }
    }

    private void skip() throws Throwable {
        try {
            int count = 0;
            for (byte[] part; (part = body.next()) != null; ) {
                count += part.length;
                if (count > SKIPPED) {
                    keeps = false;
                    break;
                }
            }
        } catch (IOException e) {
            keeps = false;
        }
        finish();
    }

    private static long millis(Duration limit) {
        try {
            return Math.max(1, limit.toMillis());
        } catch (ArithmeticException e) {
            return Long.MAX_VALUE;
        }
    }

    /** Sends the request. */
    private Answer answer(HttpRequestImpl request) throws Throwable {
        Duration limit = request.timeout().orElse(null);
        if (limit == null) return retried(request);
        CompletableFuture<Boolean> clock = new CompletableFuture<>();
        clock.thenAccept(late -> {
            if (!late) return;
            control.late();
            // The code of the program may still have the thread.
            fail(control.why());
        });
        clock.completeOnTimeout(true, millis(limit), TimeUnit.MILLISECONDS);
        try {
            return retried(request);
        } finally {
            clock.complete(false);
        }
    }

    private Answer retried(HttpRequestImpl request) throws Throwable {
        try {
            return once(request, true);
        } catch (IOException e) {
            // A server may close a connection when it was idle for too long.
            boolean again = silent && !wire.heard && control.why() == null && (request.method().equals("GET") || request.method().equals("HEAD"));
            close();
            if (!again) throw e;
            return once(request, false);
        }
    }

    private Answer once(HttpRequestImpl request, boolean kept) throws Throwable {
        silent = false;
        noTunnel = false;
        body = null;
        Answer refused = open(request, kept);
        if (refused != null) return refused;
        wire.connected = true;
        HttpRequest.BodyPublisher publisher = request.bodyPublisher().orElse(null);
        long length = publisher == null ? 0 : publisher.contentLength();
        byte[] head = head(request, publisher != null, length);
        IOException failed = null;
        boolean sent = true;
        Answer answer = null;
        silent = true;
        try {
            wire.write(head, head.length);
        } catch (IOException e) {
            failed = e;
        }
        if (failed == null && request.expectContinue()) {
            answer = hear(true);
            sent = answer == null;
            if (!sent && length == 0) sent = true;
        }
        if (failed == null && answer == null && length != 0) {
            silent = false;
            failed = upload(publisher, length);
            silent = true;
        }
        if (answer == null) {
            try {
                answer = hear(false);
            } catch (IOException e) {
                // A server that does not want the rest may say why before it closes the connection.
                throw failed != null && !wire.heard ? failed : e;
            }
        }
        silent = false;
        body = wire.new Body(answer.headers, request.method().equals("HEAD") || answer.status == 204 || answer.status == 304);
        keeps = answer.keeps && body.exact() && failed == null && sent;
        if (client.cookies != null) {
            Map<String, List<String>> fields = answer.headers.map();
            call(() -> {
                client.cookies.put(request.uri(), fields);
                return null;
            });
        }
        return answer;
    }

    /** The real answer, or null if the server only wants the body now. */
    private Answer hear(boolean waits) throws IOException {
        for (;;) {
            Answer answer = wire.head();
            if (answer.status == 101) throw new ProtocolException("Unexpected 101 response, when not upgrading");
            if (answer.status >= 200) return answer;
            if (waits && answer.status == 100) return null;
        }
    }

    private static boolean secure(URI uri) {
        return "https".equalsIgnoreCase(uri.getScheme());
    }

    private static int port(URI uri) {
        return uri.getPort() >= 0 ? uri.getPort() : secure(uri) ? 443 : 80;
    }

    /** As a name of a host is written elsewhere: an IPv6 address without the brackets. */
    private static String host(URI uri) {
        String host = uri.getHost();
        return host.startsWith("[") ? host.substring(1, host.length() - 1) : host;
    }

    private static InetSocketAddress proxy(List<Proxy> all) {
        if (all == null || all.isEmpty() || all.get(0).type() != Proxy.Type.HTTP) return null;
        return (InetSocketAddress) all.get(0).address();
    }

    /** Takes or makes a connection. If a proxy wants a password for it, this is the answer. */
    private Answer open(HttpRequestImpl request, boolean kept) throws Throwable {
        URI uri = request.uri();
        proxy = client.proxies == null ? null : proxy(call(() -> client.proxies.select(uri)));
        boolean secure = secure(uri);
        String target = uri.getHost().toLowerCase(Locale.ROOT) + ":" + port(uri);
        String by = proxy == null ? "" : " by " + proxy.getHostString() + ":" + proxy.getPort();
        String place = client.id + (secure ? " https " + target + by : proxy == null ? " http " + target : by);
        wire = kept ? Wire.kept(place) : null;
        if (wire != null) {
            control.on(wire);
            return null;
        }
        int limit = client.limit == null ? 0 : (int) Math.min(millis(client.limit), Integer.MAX_VALUE);
        wire = new Wire(place);
        control.on(wire);
        wire.connect(proxy == null ? host(uri) : proxy.getHostString(), proxy == null ? port(uri) : proxy.getPort(), limit);
        if (!secure) return null;
        if (proxy != null) {
            String there = uri.getHost() + ":" + port(uri);
            StringBuilder text = new StringBuilder("CONNECT ").append(there).append(" HTTP/1.1\r\nHost: ").append(there).append("\r\n");
            if (client.authenticator == null) for (String value : request.headers().allValues("Proxy-Authorization")) text.append("Proxy-Authorization: ").append(value).append("\r\n");
            byte[] head = text.append("\r\n").toString().getBytes(StandardCharsets.ISO_8859_1);
            wire.write(head, head.length);
            Answer answer = hear(false);
            if (answer.status == 407) {
                noTunnel = true;
                return answer;
            }
            if (answer.status != 200) throw new IOException("Tunnel failed, got: " + answer.status);
            wire.heard = false;
        }
        wire.secure(client.secure, host(uri), port(uri), limit);
        return null;
    }

    private static String agent() {
        return "Java-http-client/" + System.getProperty("java.version");
    }

    private static String path(URI uri) {
        String path = uri.getRawPath();
        return path == null || path.isEmpty() ? "/" : path;
    }

    private String place(URI uri, boolean ofProxy) {
        return ofProxy ? "proxy " + proxy.getHostString() + ":" + proxy.getPort() : uri.getScheme().toLowerCase(Locale.ROOT) + " " + uri.getHost().toLowerCase(Locale.ROOT) + ":" + port(uri);
    }

    private byte[] head(HttpRequestImpl request, boolean hasBody, long length) throws Throwable {
        URI uri = request.uri();
        boolean plainProxy = proxy != null && !secure(uri);
        HttpHeaders own = request.headers();
        Map<String, String> fields = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        int port = uri.getPort();
        fields.put("Host", port < 0 || port == (secure(uri) ? 443 : 80) ? uri.getHost() : uri.getHost() + ":" + port);
        if (own.firstValue("User-Agent").isEmpty()) fields.put("User-Agent", agent());
        if (hasBody && length >= 0) fields.put("Content-Length", Long.toString(length));
        if (hasBody && length < 0) fields.put("Transfer-encoding", "chunked");
        if (request.expectContinue()) fields.put("Expect", "100-Continue");
        if (client.authenticator != null) {
            String value = password != null ? password : client.passwords.find(place(uri, false), path(uri));
            if (value != null) fields.put("Authorization", value);
            value = !plainProxy ? null : proxyPassword != null ? proxyPassword : client.passwords.find(place(uri, true), "/");
            if (value != null) fields.put("Proxy-Authorization", value);
        }
        StringBuilder text = new StringBuilder(request.method()).append(' ');
        if (plainProxy) text.append(uri.getScheme()).append("://").append(uri.getRawAuthority());
        text.append(path(uri));
        if (uri.getRawQuery() != null) text.append('?').append(uri.getRawQuery());
        text.append(" HTTP/1.1\r\n");
        for (Map.Entry<String, String> field : fields.entrySet()) text.append(field.getKey()).append(": ").append(field.getValue()).append("\r\n");
        for (Map.Entry<String, List<String>> field : own.map().entrySet()) {
            String name = field.getKey();
            if (name.equalsIgnoreCase("Cookie")) continue;
            // Those that the program sets itself are only for one that asks it nothing.
            if (name.equalsIgnoreCase("Authorization") && client.authenticator != null) continue;
            if (name.equalsIgnoreCase("Proxy-Authorization") && (client.authenticator != null || !plainProxy)) continue;
            for (String value : field.getValue()) text.append(name).append(": ").append(value).append("\r\n");
        }
        List<String> cookies = new ArrayList<>();
        if (client.cookies != null) {
            Map<String, List<String>> all = call(() -> client.cookies.get(uri, own.map()));
            for (Map.Entry<String, List<String>> field : all.entrySet()) if (field.getKey().equalsIgnoreCase("Cookie")) cookies.addAll(field.getValue());
        }
        cookies.addAll(own.allValues("Cookie"));
        if (!cookies.isEmpty()) text.append("Cookie: ").append(String.join("; ", cookies)).append("\r\n");
        return text.append("\r\n").toString().getBytes(StandardCharsets.ISO_8859_1);
    }

    /** What went wrong with the connection, or null. The publisher's own problems stop the exchange. */
    private IOException upload(HttpRequest.BodyPublisher publisher, long length) throws Throwable {
        Upload upload = new Upload();
        Upload.Count count = new Upload.Count(length);
        control.waits(upload);
        try {
            call(() -> {
                publisher.subscribe(upload);
                return null;
            });
            Flow.Subscription subscription = upload.subscription(control);
            for (;;) {
                if (subscription != null) {
                    call(() -> {
                        subscription.request(1);
                        return null;
                    });
                }
                ByteBuffer part = upload.next(control);
                if (part == null) break;
                int size = part.remaining();
                count.add(size);
                if (size == 0) continue;
                byte[] before = length >= 0 ? new byte[0] : (Integer.toHexString(size) + "\r\n").getBytes(StandardCharsets.ISO_8859_1);
                byte[] bytes = new byte[before.length + size + (length >= 0 ? 0 : 2)];
                System.arraycopy(before, 0, bytes, 0, before.length);
                part.get(bytes, before.length, size);
                if (length < 0) {
                    bytes[bytes.length - 2] = '\r';
                    bytes[bytes.length - 1] = '\n';
                }
                try {
                    wire.write(bytes, bytes.length);
                } catch (IOException e) {
                    return e;
                }
            }
            count.end();
            if (length < 0) {
                byte[] end = "0\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1);
                try {
                    wire.write(end, end.length);
                } catch (IOException e) {
                    return e;
                }
            }
            return null;
        } finally {
            control.waits(null);
            call(() -> {
                upload.cancel();
                return null;
            });
        }
    }

    /** The request that this answer asks for, or null if it is for the program. */
    private HttpRequestImpl next(HttpRequestImpl request, Answer answer) throws Throwable {
        if (noTunnel) {
            if (client.authenticator != null) offers(answer, "Proxy-Authenticate");
            return null;
        }
        URI uri = request.uri();
        if (client.authenticator != null) {
            if (password != null && answer.status != 401) {
                client.passwords.took(place(uri, false), path(uri), password);
                password = null;
            }
            if (proxyPassword != null && answer.status != 407) {
                client.passwords.took(place(uri, true), "/", proxyPassword);
                proxyPassword = null;
            }
            if (answer.status == 401 || answer.status == 407 && proxy != null) {
                String said = ask(uri, answer, answer.status == 407);
                if (said == null) return null;
                if (answer.status == 407) {
                    proxyPassword = said;
                } else {
                    password = said;
                }
                return request;
            }
        }
        if (client.policy == HttpClient.Redirect.NEVER) return null;
        String method = switch (answer.status) {
            case 301, 302 -> request.method().equals("POST") ? "GET" : request.method();
            case 303 -> "GET";
            case 307, 308 -> request.method();
            default -> null;
        };
        if (method == null) return null;
        String location = answer.headers.firstValue("Location").orElse(null);
        if (location == null) throw new UncheckedIOException(new IOException("Invalid redirection"));
        URI to = uri.resolve(URI.create(location));
        if (client.policy == HttpClient.Redirect.NORMAL && !uri.getScheme().equalsIgnoreCase(to.getScheme()) && !secure(to)) return null;
        if (redirections == MOST_REDIRECTIONS) return null;
        redirections++;
        if (to.getHost() == null) throw new IllegalArgumentException("unsupported URI " + to);
        boolean same = place(uri, false).equals(place(to, false));
        // Another server must not get to know these.
        return request.to(to, method, same ? request.headers() : HttpHeaders.of(request.headers().map(), (name, value) -> !name.equalsIgnoreCase("Authorization") && !name.equalsIgnoreCase("Cookie")));
    }

    private static List<String> offers(Answer answer, String name) throws IOException {
        List<String> fields = answer.headers.allValues(name);
        if (fields.isEmpty()) throw new IOException(name + " header missing for response code " + answer.status);
        return fields;
    }

    /** Null if the server wants another kind of password. */
    private String ask(URI uri, Answer answer, boolean ofProxy) throws Throwable {
        String name = ofProxy ? "Proxy-Authenticate" : "WWW-Authenticate";
        String challenge = Passwords.challenge(offers(answer, name));
        if (challenge == null) return null;
        client.passwords.refused(place(uri, ofProxy), ofProxy ? "/" : path(uri));
        if (questions == MOST_QUESTIONS) throw new IOException("too many authentication attempts. Limit: 3");
        questions++;
        String host = ofProxy ? proxy.getHostString() : uri.getHost();
        int port = ofProxy ? proxy.getPort() : uri.getPort();
        String realm = Passwords.realm(challenge);
        PasswordAuthentication said = call(() -> Authenticator.requestPasswordAuthentication(client.authenticator, host, null, port, uri.getScheme(), realm, "basic", uri.toURL(), ofProxy ? Authenticator.RequestorType.PROXY : Authenticator.RequestorType.SERVER));
        if (said == null) throw new IOException("No credentials provided");
        return Passwords.basic(said.getUserName(), said.getPassword());
    }

    private void follow(HttpRequestImpl request, Answer answer, HttpResponse<T> previous, HttpResponse.BodySubscriber<T> to) {
        to.getBody().whenComplete((value, e) -> {
            if (e == null) {
                complete(new HttpResponseImpl<T>(request, answer, previous, value));
            } else {
                fail(e);
            }
        });
    }

    private void deliver(HttpRequestImpl request, Answer answer, HttpResponse<T> previous) throws Throwable {
        if (noTunnel) {
            close();
            complete(new HttpResponseImpl<T>(request, answer, previous, null));
            return;
        }
        HttpResponse.BodySubscriber<T> to = call(() -> handler.apply(answer));
        if (ResponseSubscribers.reads(to)) {
            // This thread has to bring what that one waits for.
            client.threads().execute(() -> {
                try {
                    follow(request, answer, previous, to);
                } catch (Throwable e) {
                    fail(e);
                }
            });
        } else {
            call(() -> {
                follow(request, answer, previous, to);
                return null;
            });
        }
        call(() -> {
            to.onSubscribe(control);
            return null;
        });
        try {
            while (!body.ended()) {
                if (!control.wanted()) {
                    close();
                    return;
                }
                byte[] part = body.next();
                if (part == null) break;
                call(() -> {
                    to.onNext(List.of(ByteBuffer.wrap(part).asReadOnlyBuffer()));
                    return null;
                });
            }
        } catch (Throwable e) {
            close();
            Throwable why = control.reason(e);
            call(() -> {
                to.onError(why);
                return null;
            });
            throw why;
        }
        finish();
        call(() -> {
            to.onComplete();
            return null;
        });
    }
}
