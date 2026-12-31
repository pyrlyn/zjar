package sun.net.www.protocol.http;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Authenticator;
import java.net.ConnectException;
import java.net.CookieHandler;
import java.net.HttpRetryException;
import java.net.InetSocketAddress;
import java.net.MalformedURLException;
import java.net.ProtocolException;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLSession;
import sun.net.www.Fields;

public class HttpURLConnection extends java.net.HttpURLConnection {
    private static final int MOST_REDIRECTS = 20;
    private static final int WAIT_FOR_CONTINUE = 5000;

    /** By the properties when the first connection is made. */
    private static final String AGENT = agent();

    /** Null if the selector is asked. */
    private final Proxy given;
    private Proxy proxy;
    private Authenticator authenticator;
    /** What the program asks for. */
    private Fields asked = new Fields();
    /** All of the request, with its first line; null before it. */
    private Fields sent;
    private Fields answer = new Fields();
    /** Until the data of an answer has it. */
    private Link link;
    private SSLSession session;
    private Upload upload;
    private Body body;
    private InputStream error;
    private Exception problem;
    private Passwords words;
    private Passwords proxyWords;
    private int again;

    protected HttpURLConnection(URL u, Proxy p) throws IOException {
        super(u);
        if (u.toString().indexOf('\n') >= 0) throw new MalformedURLException("Illegal character in URL");
        given = p;
    }

    private static String agent() {
        String agent = System.getProperty("http.agent");
        return (agent == null ? "" : agent + " ") + "Java/" + System.getProperty("java.version");
    }

    /** Null for plain HTTP. */
    protected Layer layer() {
        return null;
    }

    protected final SSLSession session() {
        if (session == null || body != null && body.isClosed()) throw new IllegalStateException("connection not yet open");
        return session;
    }

    // What the program asks for

    /** Those that a program may not say. Java ignores them. */
    private static boolean own(String name, String value) {
        String low = name.toLowerCase(Locale.ROOT);
        return switch (low) {
            case "connection" -> !"close".equalsIgnoreCase(value);
            case "access-control-request-headers", "access-control-request-method", "content-length", "content-transfer-encoding", "host", "keep-alive", "origin", "trailer", "transfer-encoding", "upgrade", "via" -> !Boolean.getBoolean("sun.net.http.allowRestrictedHeaders");
            default -> low.startsWith("sec-");
        };
    }

    /** A line may end only if the next one goes on with it. */
    private static void check(String name, String value) {
        if (name.indexOf('\n') >= 0 || name.indexOf(':') >= 0) throw new IllegalArgumentException("Illegal character(s) in message header field: " + name);
        if (value == null) return;
        for (int at = value.indexOf('\n'); at >= 0; at = value.indexOf('\n', at + 1)) {
            char next = at + 1 < value.length() ? value.charAt(at + 1) : 0;
            if (next != ' ' && next != '\t') throw new IllegalArgumentException("Illegal character(s) in message header value: " + value);
        }
    }

    private void ask(String key, String value, boolean more) {
        if (connected) throw new IllegalStateException("Already connected");
        if (key == null) throw new NullPointerException("key is null");
        check(key, value);
        if (own(key, value)) return;
        if (more) asked.add(key, value);
        else asked.set(key, value);
    }

    public synchronized void setRequestProperty(String key, String value) {
        ask(key, value, false);
    }

    public synchronized void addRequestProperty(String key, String value) {
        ask(key, value, true);
    }

    public synchronized String getRequestProperty(String key) {
        if (key == null || key.equalsIgnoreCase("Authorization") || key.equalsIgnoreCase("Proxy-Authorization")) return null;
        return (sent != null ? sent : asked).get(key);
    }

    public synchronized Map<String, List<String>> getRequestProperties() {
        if (connected) throw new IllegalStateException("Already connected");
        return asked.all("Authorization", "Proxy-Authorization");
    }

    public synchronized void setRequestMethod(String method) throws ProtocolException {
        if (connected) throw new IllegalStateException("Already connected");
        super.setRequestMethod(method);
    }

    public synchronized void setAuthenticator(Authenticator auth) {
        if (connected) throw new IllegalStateException("Authenticator must be set before connecting");
        authenticator = Objects.requireNonNull(auth);
    }

    // The connection

    private boolean streaming() {
        return fixedContentLength != -1 || fixedContentLengthLong != -1 || chunkLength != -1;
    }

    private static int port(URL url) {
        return url.getPort() == -1 ? url.getDefaultPort() : url.getPort();
    }

    private static URI uri(URL url) {
        try {
            return new URI(url.toString());
        } catch (URISyntaxException e) {
            // With what an address does not allow.
        }
        try {
            return new URI(url.getProtocol(), url.getAuthority(), url.getPath(), url.getQuery(), null);
        } catch (URISyntaxException e) {
            return null;
        }
    }

    private void open(boolean kept) throws IOException {
        if (given != null) {
            proxy = given;
            link = to(given, kept);
        } else {
            ProxySelector selector = ProxySelector.getDefault();
            if (selector == null) {
                proxy = Proxy.NO_PROXY;
                link = to(proxy, kept);
            } else {
                select(selector, kept);
            }
        }
        connected = true;
        session = link.session;
        link.timeout(getReadTimeout());
    }

    private void select(ProxySelector selector, boolean kept) throws IOException {
        URI uri = uri(url);
        List<Proxy> all;
        try {
            all = selector.select(uri);
        } catch (IllegalArgumentException e) {
            throw new IOException("Failed to select a proxy", e);
        }
        IOException last = null;
        for (Proxy one : all == null || all.isEmpty() ? List.of(Proxy.NO_PROXY) : all) {
            try {
                link = to(one, kept);
                proxy = one;
                return;
            } catch (IOException e) {
                if (one.type() != Proxy.Type.DIRECT) selector.connectFailed(uri, one.address(), e);
                last = e;
            }
        }
        throw last;
    }

    private Link to(Proxy proxy, boolean kept) throws IOException {
        if (proxy.type() == Proxy.Type.SOCKS) sun.net.www.Handlers.stop("a connection through a proxy");
        if (proxy.type() == Proxy.Type.DIRECT) return Link.to("", url.getHost(), port(url), getConnectTimeout(), getReadTimeout(), kept, layer());
        if (layer() != null) sun.net.www.Handlers.stop("HTTPS through a proxy");
        InetSocketAddress address = (InetSocketAddress) proxy.address();
        return Link.to("proxy ", address.getHostString(), address.getPort(), getConnectTimeout(), getReadTimeout(), kept, null);
    }

    public synchronized void connect() throws IOException {
        if (!connected) open(true);
    }

    public synchronized void disconnect() {
        session = null;
        if (body != null) body.abandon();
        else drop();
    }

    private void drop() {
        if (link != null) link.close();
        link = null;
    }

    public synchronized boolean usingProxy() {
        return proxy != null && proxy.type() != Proxy.Type.DIRECT;
    }

    // The request

    /** What stands in the first line. */
    private String place() {
        String file = url.getFile();
        if (usingProxy()) return url.getProtocol() + "://" + url.getHost() + (url.getPort() == -1 ? "" : ":" + url.getPort()) + file;
        return file.startsWith("/") ? file : "/" + file;
    }

    private String placeOfWords(boolean ofProxy) {
        if (!ofProxy) return "server " + url.getHost().toLowerCase(Locale.ROOT) + ":" + port(url);
        InetSocketAddress address = (InetSocketAddress) proxy.address();
        return "proxy " + address.getHostString().toLowerCase(Locale.ROOT) + ":" + address.getPort();
    }

    /** `Thu, 01 Jan 1970 00:00:01 GMT`. `java.time` can do it too, but would make each program with an address larger. */
    @SuppressWarnings("deprecation")
    private static String date(long time) {
        String text = new Date(time).toGMTString();
        int day = (int) Math.floorMod(Math.floorDiv(time, 86_400_000L) + 4, 7L);
        return "SunMonTueWedThuFriSat".substring(3 * day, 3 * day + 3) + (text.charAt(1) == ' ' ? ", 0" : ", ") + text;
    }

    private void prepare() {
        sent = new Fields();
        sent.add(method + " " + place() + " HTTP/1.1", null);
        if (usingProxy() && !asked.has("Proxy-Authorization")) {
            Passwords known = Passwords.before(authenticator, placeOfWords(true), "/");
            if (known != null) sent.add("Proxy-authorization", known.value(method, place()));
        }
        for (int i = 0; i < asked.size(); i++) sent.add(asked.name(i), asked.value(i));
        if (!getUseCaches()) {
            sent.setIfMissing("Cache-Control", "no-cache");
            sent.setIfMissing("Pragma", "no-cache");
        }
        sent.setIfMissing("User-Agent", AGENT);
        int port = url.getPort();
        sent.setIfMissing("Host", url.getHost() + (port == -1 || port == url.getDefaultPort() ? "" : ":" + port));
        sent.setIfMissing("Accept", "text/html, image/gif, image/jpeg, */*; q=0.2");
        if (!sent.has("Connection")) sent.add(usingProxy() ? "Proxy-Connection" : "Connection", "keep-alive");
        if (!sent.has("Authorization")) {
            Passwords known = Passwords.before(authenticator, placeOfWords(false), url.getPath());
            if (known != null) sent.add("Authorization", known.value(method, place()));
        }
        if (getIfModifiedSince() != 0) sent.setIfMissing("If-Modified-Since", date(getIfModifiedSince()));
    }

    /** Of the data. A length of -1 is one of chunks. */
    private void prepareData(long length) {
        if (!method.equals("PUT")) sent.setIfMissing("Content-type", "application/x-www-form-urlencoded");
        if (length < 0) sent.set("Transfer-Encoding", "chunked");
        else sent.set("Content-Length", Long.toString(length));
    }

    private void prepareCookies() throws IOException {
        CookieHandler cookies = CookieHandler.getDefault();
        URI uri = cookies == null ? null : uri(url);
        if (uri == null) return;
        String own = sent.get("Cookie");
        sent.remove("Cookie");
        sent.remove("Cookie2");
        for (Map.Entry<String, List<String>> field : cookies.get(uri, sent.all("Authorization", "Proxy-Authorization")).entrySet()) {
            String name = field.getKey();
            if (!"Cookie".equalsIgnoreCase(name) && !"Cookie2".equalsIgnoreCase(name) || field.getValue() == null || field.getValue().isEmpty()) continue;
            String value = String.join("; ", field.getValue());
            check(name, value);
            sent.add(name, value);
        }
        String its = sent.get("Cookie");
        if (own != null) sent.set("Cookie", its == null ? own : its + ";" + own);
    }

    private void sendHead() throws IOException {
        StringBuilder head = new StringBuilder();
        for (int i = 0; i < sent.size(); i++) {
            head.append(sent.name(i));
            if (sent.value(i) != null) head.append(": ").append(sent.value(i));
            else if (i > 0) head.append(':');
            head.append("\r\n");
        }
        link.out.write(head.append("\r\n").toString().getBytes(StandardCharsets.UTF_8));
    }

    public synchronized OutputStream getOutputStream() throws IOException {
        if (!doOutput) throw new ProtocolException("cannot write to a URLConnection if doOutput=false - call setDoOutput(true)");
        if (method.equals("GET")) method = "POST";
        if (method.equals("TRACE")) throw new ProtocolException("HTTP method TRACE doesn't support output");
        if (body != null) throw new ProtocolException("Cannot write output after reading input.");
        if (problem != null) throw again(problem);
        if (upload != null) return upload;
        try {
            connect();
            if (!streaming()) {
                upload = new Upload.Kept();
                return upload;
            }
            long length = fixedContentLengthLong != -1 ? fixedContentLengthLong : fixedContentLength;
            prepare();
            prepareData(length);
            prepareCookies();
            sendHead();
            if ("100-continue".equalsIgnoreCase(sent.get("Expect"))) waitForContinue();
            upload = length < 0 ? new Upload.Chunked(link, chunkLength) : new Upload.Fixed(link, length);
            return upload;
        } catch (IOException | RuntimeException e) {
            problem = e;
            drop();
            throw e;
        }
    }

    /** A server that says nothing gets the data after some time. */
    private void waitForContinue() throws IOException {
        link.out.flush();
        link.timeout(getReadTimeout() > 0 ? getReadTimeout() : WAIT_FOR_CONTINUE);
        try {
            int code = readHead();
            if (code != 100) {
                responseCode = code;
                throw new ProtocolException("Server rejected operation");
            }
            answer = new Fields();
        } catch (SocketTimeoutException e) {
            // Then without it.
        } finally {
            link.timeout(getReadTimeout());
        }
    }

    // The answer

    /** The code, or -1 if it is none of HTTP. */
    private int readHead() throws IOException {
        String start = Head.line(link.in);
        if (start == null) throw new SocketException("Unexpected end of file from server");
        answer = new Fields();
        if (!start.startsWith("HTTP/1.")) {
            answer.add("Content-type", "unknown/unknown");
            return -1;
        }
        answer.add(null, start.trim());
        Head.fields(link.in, answer);
        String[] parts = start.split(" ", 3);
        try {
            return parts.length < 2 ? -1 : Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private int readAnswer() throws IOException {
        int code = readHead();
        while (code == 100) code = readHead();
        return code;
    }

    /** Sends the request, if it was not sent with its data, and reads the first part of the answer. Once more with a new connection if nothing came. */
    private int exchange() throws IOException {
        if (streaming() && upload != null) {
            upload.finish();
            return readAnswer();
        }
        for (boolean second = false;; second = true) {
            try {
                sendHead();
                if (upload instanceof Upload.Kept kept) kept.data.writeTo(link.out);
                link.out.flush();
                return readAnswer();
            } catch (SocketTimeoutException | ProtocolException e) {
                throw e;
            } catch (IOException e) {
                drop();
                if (second || streaming()) throw e;
            }
            open(false);
        }
    }

    /** An attribute without a value. */
    private static boolean onlyHttp(String cookie) {
        for (String part : cookie.split(";")) if (part.trim().equalsIgnoreCase("HttpOnly")) return true;
        return false;
    }

    /** What only a server and the handler of the cookies may know is hidden from the program, if there is a handler. */
    private void takeCookies() throws IOException {
        CookieHandler cookies = CookieHandler.getDefault();
        URI uri = cookies == null ? null : uri(url);
        if (uri == null) return;
        cookies.put(uri, answer.all());
        Fields visible = new Fields();
        for (int i = 0; i < answer.size(); i++) {
            String name = answer.name(i);
            boolean hidden = ("Set-Cookie".equalsIgnoreCase(name) || "Set-Cookie2".equalsIgnoreCase(name)) && onlyHttp(answer.value(i));
            visible.add(name, hidden ? "" : answer.value(i));
        }
        answer = visible;
    }

    private Body body(int code) {
        String connection = answer.get(usingProxy() ? "Proxy-Connection" : "Connection");
        if (connection == null) connection = answer.get("Connection");
        boolean keep = answer.value(0).startsWith("HTTP/1.0") ? "keep-alive".equalsIgnoreCase(connection) : !"close".equalsIgnoreCase(connection);
        if ("close".equalsIgnoreCase(sent.get("Connection")) || "false".equalsIgnoreCase(System.getProperty("http.keepAlive"))) keep = false;
        long length = answer.get("Content-Length") == null ? Body.UNTIL_THE_END : Math.max(Body.UNTIL_THE_END, getLong("Content-Length"));
        if ("chunked".equalsIgnoreCase(answer.get("Transfer-Encoding"))) length = Body.CHUNKS;
        if (method.equals("HEAD") || code == HTTP_NO_CONTENT || code == HTTP_NOT_MODIFIED) length = 0;
        Body its = new Body(link, answer, length, keep);
        link = null;
        return its;
    }

    private long getLong(String name) {
        try {
            return Long.parseLong(answer.get(name));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public synchronized InputStream getInputStream() throws IOException {
        if (!doInput) throw new ProtocolException("Cannot read from URLConnection if doInput=false (call setDoInput(true))");
        if (problem != null) throw again(problem);
        if (body != null) return body;
        try {
            return answered();
        } catch (IOException | RuntimeException e) {
            problem = e;
            if (error == null) disconnect();
            throw e;
        }
    }

    private InputStream answered() throws IOException {
        while (true) {
            if (link == null) open(true);
            if (!(streaming() && upload != null)) {
                if (sent == null) prepare();
                if (upload instanceof Upload.Kept kept) {
                    kept.finish();
                    prepareData(kept.data.size());
                }
                prepareCookies();
            }
            int code = exchange();
            takeCookies();
            if (code == -1) throw new IOException("Invalid Http response");
            Body its = body(code);
            body = its;
            if (code == HTTP_PROXY_AUTH && usingProxy() && authorized(true) || code == HTTP_UNAUTHORIZED && authorized(false) || redirected(code)) {
                its.close();
                body = null;
                if (++again >= MOST_REDIRECTS) {
                    answer = new Fields();
                    throw new ProtocolException("Server redirected too many  times (" + again + ")");
                }
                continue;
            }
            if (code < 400) return its;
            if (answer.get("Content-Length") == null || getLong("Content-Length") != 0) error = its;
            if (code == HTTP_NOT_FOUND || code == HTTP_GONE) throw new FileNotFoundException(url.toString());
            throw new IOException("Server returned HTTP response code: " + code + " for URL: " + url);
        }
    }

    /** Whether there is a name and a password to ask with once more. */
    private boolean authorized(boolean ofProxy) throws IOException {
        if (streaming()) throw new HttpRetryException("cannot retry due to " + (ofProxy ? "proxy" : "server") + " authentication, in streaming mode", ofProxy ? HTTP_PROXY_AUTH : HTTP_UNAUTHORIZED);
        List<String> fields = new java.util.ArrayList<>();
        for (int i = 0; i < answer.size(); i++) if ((ofProxy ? "Proxy-Authenticate" : "WWW-Authenticate").equalsIgnoreCase(answer.name(i))) fields.add(answer.value(i));
        InetSocketAddress address = ofProxy ? (InetSocketAddress) proxy.address() : null;
        Passwords its = Passwords.of(authenticator, ofProxy, placeOfWords(ofProxy), ofProxy ? address.getHostString() : url.getHost(), ofProxy ? address.getPort() : port(url), url, fields, ofProxy ? proxyWords : words);
        if (ofProxy) proxyWords = its;
        else words = its;
        if (its == null) return false;
        sent.set(ofProxy ? "Proxy-authorization" : "Authorization", its.value(method, place()));
        return true;
    }

    /** Whether the answer is somewhere else. */
    private boolean redirected(int code) throws IOException {
        if (!instanceFollowRedirects || code < 300 || code > 307 || code == HTTP_NOT_MODIFIED || code == HTTP_USE_PROXY || code == 306) return false;
        String to = answer.get("Location");
        if (to == null) return false;
        URL next = new URL(url, to);
        if (!next.getProtocol().equalsIgnoreCase(url.getProtocol())) return false;
        if (streaming()) throw new HttpRetryException("cannot retry due to redirection, in streaming mode", code, to);
        if (method.equals("POST") && code != 307) {
            method = "GET";
            asked = new Fields();
            upload = null;
        } else if (!next.getHost().equalsIgnoreCase(url.getHost()) || port(next) != port(url)) {
            // They are for the first server.
            asked.remove("Authorization");
            asked.remove("Cookie");
        }
        url = next;
        sent = null;
        words = null;
        return true;
    }

    /** The same problem once more, with where it was first. */
    private static IOException again(Exception problem) {
        if (problem instanceof RuntimeException unchecked) throw unchecked;
        String text = problem.getMessage();
        IOException same = switch (problem.getClass().getName()) {
            case "java.io.IOException" -> new IOException(text);
            case "java.io.FileNotFoundException" -> new FileNotFoundException(text);
            case "java.net.ConnectException" -> new ConnectException(text);
            case "java.net.MalformedURLException" -> new MalformedURLException(text);
            case "java.net.ProtocolException" -> new ProtocolException(text);
            case "java.net.SocketException" -> new SocketException(text);
            case "java.net.SocketTimeoutException" -> new SocketTimeoutException(text);
            case "java.net.UnknownHostException" -> new UnknownHostException(text);
            case "javax.net.ssl.SSLException" -> new SSLException(text);
            case "javax.net.ssl.SSLHandshakeException" -> new SSLHandshakeException(text);
            default -> null;
        };
        if (same == null) return (IOException) problem;
        same.initCause(problem);
        return same;
    }

    public synchronized InputStream getErrorStream() {
        return error;
    }

    /** False if there is none. */
    private boolean find() {
        try {
            getInputStream();
        } catch (IOException e) {
            // It can have fields too.
        }
        return answer.size() > 0;
    }

    public synchronized String getHeaderField(String name) {
        find();
        return answer.get(name);
    }

    public synchronized String getHeaderField(int n) {
        find();
        return answer.value(n);
    }

    public synchronized String getHeaderFieldKey(int n) {
        find();
        return answer.name(n);
    }

    public synchronized Map<String, List<String>> getHeaderFields() {
        return find() ? answer.all() : Collections.emptyMap();
    }
}
