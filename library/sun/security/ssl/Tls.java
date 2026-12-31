package sun.security.ssl;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.net.Socket;
import java.net.SocketException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLProtocolException;
import javax.net.ssl.X509ExtendedTrustManager;
import javax.net.ssl.X509TrustManager;

/** What a socket and its streams share. So the streams do not lead back to the socket. The object itself is the lock for the connection of the system, which one thread reads from while another one writes. */
final class Tls {
    private static final String VERSION = "TLSv1.2";
    /** The first byte of what a server can say. */
    private static final int CHANGE = 20;
    private static final int ALERT = 21;
    private static final int HANDSHAKE = 22;
    private static final int HEAD = 5;
    private static final int FATAL = 2;

    private final Trust trust;
    /** What the bytes come and go through. */
    final Socket socket;
    private final boolean closesSocket;
    /** The one of the program. */
    WeakReference<SSLSocketImpl> itself;
    /** For the name in the certificate, and for the server. Null if it is not known. */
    String host;
    /** Whether the certificate must be for `host`. */
    String identification;
    List<String> protocols = List.of("TLSv1.3", VERSION);
    private final Object handshaking = new Object();
    private final Object writing = new Object();
    private final byte[] from = new byte[16709];
    private final byte[] to = new byte[16709];
    /** Of the system. 0 before the handshake and after the end. */
    private long tls;
    private SSLSessionImpl session;
    /** How the server asked who the client is. Null if it did not. */
    private Request request;
    /** What the client said. Null if it did not. */
    private Identity identity;
    private SSLException problem;
    private boolean heard;
    // The record of the server that `listen` is in: how many bytes of it there were, its type and size, and the first byte in it.
    private int known;
    private int type;
    private int left;
    private int level;
    /** What comes now is encrypted. */
    private boolean secret;
    boolean closed;
    /** The server said that this is the end. */
    boolean ended;
    /** This side said so. */
    boolean finished;

    Tls(Trust trust, Socket socket, String host, boolean closesSocket) {
        this.trust = trust;
        this.socket = socket;
        this.host = host;
        this.closesSocket = closesSocket;
    }

    private void needOpen() throws SocketException {
        if (closed) throw new SocketException("Socket is closed");
    }

    /** Null before the handshake. */
    synchronized SSLSessionImpl session() {
        return session;
    }

    // Each has the lock while it uses what `free` takes away.

    private synchronized int step() throws SocketException {
        if (tls == 0) throw new SocketException("Socket is closed");
        return TlsCalls.handshake(tls);
    }

    private synchronized int pull(byte[] bytes, int offset, int count) throws SocketException {
        if (tls == 0) throw new SocketException(closed ? "Socket closed" : "Connection or outbound has closed");
        return TlsCalls.read(tls, bytes, offset, count);
    }

    private synchronized int push(byte[] bytes, int offset, int count) throws SocketException {
        if (tls == 0) throw new SocketException(closed ? "Socket is closed" : "Connection or outbound has closed");
        return TlsCalls.write(tls, bytes, offset, count);
    }

    private synchronized int take() {
        return tls == 0 ? 0 : TlsCalls.take(tls, to);
    }

    private synchronized void feed(int count) {
        if (tls != 0) TlsCalls.feed(tls, from, count);
    }

    private synchronized void free() {
        if (tls != 0) TlsCalls.free(tls);
        tls = 0;
    }

    private synchronized void end() {
        if (tls != 0) TlsCalls.end(tls);
    }

    /** Sends what there is to send. Two threads do not mix it. */
    private void flush() throws IOException {
        synchronized (writing) {
            OutputStream out = socket.getOutputStream();
            for (int count = take(); count > 0; count = take()) out.write(to, 0, count);
            out.flush();
        }
    }

    /** Waits for something from the server. Only the thread that reads or makes the handshake does this. */
    private void fill() throws IOException {
        int count = socket.getInputStream().read(from);
        if (count > 0 && !heard) {
            heard = true;
            if (from[0] != HANDSHAKE && from[0] != ALERT) throw new SSLException("Unsupported or unrecognized SSL message");
        }
        listen(count);
        feed(count);
    }

    /** The system does not say which alert it was, so this looks for one in what is not encrypted. */
    private void listen(int count) throws SSLException {
        for (int i = 0; i < count && !secret; i++) {
            int one = from[i] & 0xFF;
            if (known == 0) type = one;
            else if (known == 3) left = one << 8;
            else if (known == 4) left |= one;
            else if (known == 5) level = one;
            else if (known == 6 && type == ALERT && left == 2) {
                SSLException problem = Names.handshakeAlert(level == FATAL, one);
                if (problem != null) throw problem;
            }
            if (++known >= HEAD && known == HEAD + left) {
                known = 0;
                left = 0;
                secret = type == CHANGE;
            }
        }
    }

    /** As the server sent them. */
    private synchronized List<byte[]> certificates() {
        List<byte[]> all = new ArrayList<>();
        while (true) {
            byte[] one = new byte[tls == 0 ? 0 : TlsCalls.certificate(tls, all.size(), new byte[0])];
            if (one.length == 0) return all;
            TlsCalls.certificate(tls, all.size(), one);
            all.add(one);
        }
    }

    /** What the server takes certificates to be signed with. Null if it did not say. */
    List<String> algorithms() {
        Request request = this.request;
        return request == null ? null : request.algorithms();
    }

    /** Says who the client is, or nothing. */
    private void identify() throws IOException {
        byte[] bytes;
        synchronized (this) {
            if (tls == 0) throw new SocketException("Socket is closed");
            bytes = new byte[TlsCalls.request(tls, new byte[0])];
            TlsCalls.request(tls, bytes);
        }
        request = new Request(bytes);
        request.check();
        if (trust.keys == null) return;
        SSLSocketImpl one = itself.get();
        Identity chosen = Identity.choose(trust.keys, request, one != null ? one : new SSLSocketImpl(this));
        if (chosen == null) return;
        synchronized (this) {
            if (tls == 0) throw new SocketException("Socket is closed");
            chosen.use(tls);
        }
        identity = chosen;
    }

    private void check() throws IOException {
        int most = Integer.getInteger("jdk.tls.maxCertificateChainLength", 10);
        if (certificates().size() > most) throw new SSLProtocolException("The certificate chain length (" + Math.max(most + 1, 1) + ") exceeds the maximum allowed length (" + most + ")");
        X509TrustManager manager = trust.manager();
        if (manager != null) {
            check(manager);
            return;
        }
        int code;
        synchronized (this) {
            if (tls == 0) throw new SocketException("Socket is closed");
            code = TlsCalls.check(tls, null);
            if (code != 0) throw Names.untrusted(code);
        }
        checkName();
    }

    /** What the program says about them. */
    private void check(X509TrustManager manager) throws IOException {
        X509Certificate[] chain = SSLSessionImpl.chain(certificates());
        String suite;
        synchronized (this) {
            if (tls == 0) throw new SocketException("Socket is closed");
            suite = Suites.name(TlsCalls.suite(tls));
        }
        String how = suite.substring(suite.indexOf('_') + 1, suite.indexOf("_WITH_"));
        try {
            if (manager instanceof X509ExtendedTrustManager all) {
                // As in Java, such a one does all of it.
                SSLSocketImpl one = itself.get();
                all.checkServerTrusted(chain, how, one != null ? one : new SSLSocketImpl(this));
                return;
            }
            manager.checkServerTrusted(chain, how);
            checkName(chain[0]);
            CertificateException limit = Limits.problem(chain, manager.getAcceptedIssuers());
            if (limit != null) throw Names.problem("unsupported_certificate", limit);
        } catch (CertificateException e) {
            throw Names.problem(Names.alertFor(e), e);
        } catch (RuntimeException e) {
            throw new SSLException("(internal_error) " + e.getMessage(), e);
        }
    }

    private void checkName() throws IOException {
        if (identification == null || identification.isEmpty()) return;
        if (!identification.equalsIgnoreCase("HTTPS") && !identification.equalsIgnoreCase("LDAPS")) throw Names.problem("certificate_unknown", new CertificateException("Unknown identification algorithm: " + identification));
        SSLException other = otherName(host);
        if (other != null) throw other;
    }

    /** For a trust manager of zjar. */
    void checkName(X509Certificate cert) throws CertificateException {
        if (identification == null || identification.isEmpty()) return;
        if (!identification.equalsIgnoreCase("HTTPS") && !identification.equalsIgnoreCase("LDAPS")) throw new CertificateException("Unknown identification algorithm: " + identification);
        cert.getEncoded();
        String name = host == null ? "" : host.startsWith("[") && host.endsWith("]") ? host.substring(1, host.length() - 1) : host;
        Names.check(name, cert);
    }

    /** What is wrong if the certificate is not for that name, or null. */
    synchronized SSLException otherName(String host) throws IOException {
        if (host == null) return new SSLHandshakeException("(certificate_unknown) the name of the server is not known");
        if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
        if (tls == 0) throw new SocketException("Socket is closed");
        if (trust.manager() != null) return Names.otherName(host, SSLSessionImpl.chain(certificates())[0]);
        if (TlsCalls.check(tls, host) == 0) return null;
        return Names.otherName(host, certificates().get(0));
    }

    void handshake() throws IOException {
        synchronized (handshaking) {
            needOpen();
            if (session() != null) return;
            if (problem != null) throw problem;
            if (!socket.isConnected()) throw new SocketException("Socket is not connected");
            try {
                if (!protocols.contains(VERSION)) throw new SSLHandshakeException(protocols.isEmpty() ? "No appropriate protocol (protocol is disabled or cipher suites are inappropriate)" : "macOS has no other protocol than " + VERSION);
                // As in Java, only a name with a dot is one for the server.
                boolean named = host != null && host.indexOf('.') > 0 && !host.endsWith(".") && !Names.isAddress(host);
                synchronized (this) {
                    needOpen();
                    tls = TlsCalls.open(named ? host : null);
                    if (tls == 0) throw new SSLException("macOS has no TLS");
                }
                shake();
                synchronized (this) {
                    session = new SSLSessionImpl(VERSION, Suites.name(TlsCalls.suite(tls)), host, socket.getPort(), certificates(), identity == null ? null : identity.chain);
                }
            } catch (InterruptedIOException e) {
                fail();
                throw e;
            } catch (SSLException e) {
                problem = e;
                fail();
                throw e;
            } catch (IOException e) {
                fail();
                throw e;
            }
        }
    }

    private void shake() throws IOException {
        boolean isChecked = false;
        while (true) {
            int code = step();
            flush();
            if (code == 0) return;
            if (code == TlsCalls.WAITS) {
                fill();
            } else if (code == TlsCalls.CHECKS || code == TlsCalls.ASKS) {
                if (!isChecked) check();
                isChecked = true;
                if (code == TlsCalls.ASKS) identify();
            } else {
                int alert = Names.alert(code);
                if (alert >= 0) throw Names.fatal(alert);
                if (code != TlsCalls.ENDED && code != TlsCalls.CUT && code != -9806) throw new SSLHandshakeException("macOS ends the handshake with error " + code);
                SSLException problem = new SSLHandshakeException("Remote host terminated the handshake");
                problem.initCause(new EOFException("SSL peer shut down incorrectly"));
                throw problem;
            }
        }
    }

    /** Nothing works after that. */
    private void fail() {
        try {
            close();
        } catch (IOException e) {
            // There is a better one.
        }
    }

    int read(byte[] b, int off, int len) throws IOException {
        Objects.checkFromIndexSize(off, len, b.length);
        needOpen();
        if (len == 0) return 0;
        if (session() == null) handshake();
        while (true) {
            if (ended) return -1;
            int count = pull(b, off, len);
            if (count > 0) return count;
            if (count == TlsCalls.WAITS) {
                flush();
                fill();
            } else if (count == TlsCalls.ENDED || count == TlsCalls.CUT || count == -9806) {
                ended = true;
                end();
                flush();
            } else {
                int alert = Names.alert(count);
                SSLException problem = alert >= 0 ? Names.fatal(alert) : new SSLException("macOS cannot read the data and gives error " + count);
                fail();
                throw problem;
            }
        }
    }

    void write(byte[] b, int off, int len) throws IOException {
        Objects.checkFromIndexSize(off, len, b.length);
        needOpen();
        if (session() == null) handshake();
        if (ended || finished) throw new SocketException("Connection or outbound has closed");
        while (len > 0) {
            int part = Math.min(len, 16384);
            synchronized (writing) {
                int result = push(b, off, part);
                if (result != 0) throw new SSLException("macOS cannot write the data and gives error " + result);
                flush();
            }
            off += part;
            len -= part;
        }
    }

    /** How much there is without waiting is not known. */
    int available() throws IOException {
        needOpen();
        return 0;
    }

    /** Nothing more goes to the server, but it can go on. */
    void finish() throws IOException {
        if (session() == null) handshake();
        finished = true;
        end();
        flush();
    }

    void close() throws IOException {
        synchronized (this) {
            if (closed) return;
            closed = true;
        }
        try {
            if (session() != null && !ended && !finished && !socket.isClosed()) {
                end();
                flush();
            }
        } catch (IOException e) {
            // The other side does not listen any more.
        } finally {
            free();
            if (closesSocket) socket.close();
        }
    }
}
