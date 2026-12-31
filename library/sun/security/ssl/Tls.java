package sun.security.ssl;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.Socket;
import java.net.SocketException;
import java.util.List;
import java.util.Objects;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;

/** What a socket and its streams share. So the streams do not lead back to the socket. The object itself is the lock for the connection of the system, which one thread reads from while another one writes. */
final class Tls {
    private static final String VERSION = "TLSv1.2";
    /** The first byte of what a server can say. */
    private static final int ALERT = 21;
    private static final int HANDSHAKE = 22;

    private final Trust trust;
    /** What the bytes come and go through. */
    final Socket socket;
    private final boolean closesSocket;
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
    private SSLException problem;
    private boolean heard;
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
        feed(count);
    }

    private void check() throws IOException {
        byte[] anchors = trust.anchors();
        int code;
        synchronized (this) {
            if (tls == 0) throw new SocketException("Socket is closed");
            code = TlsCalls.check(tls, anchors, null);
            if (code != 0) throw Names.untrusted(code);
            if (identification == null || identification.isEmpty()) return;
        }
        if (!identification.equalsIgnoreCase("HTTPS") && !identification.equalsIgnoreCase("LDAPS")) throw new SSLHandshakeException("(certificate_unknown) Unknown identification algorithm: " + identification);
        SSLException other = otherName(host);
        if (other != null) throw other;
    }

    /** What is wrong if the certificate is not for that name, or null. */
    synchronized SSLException otherName(String host) throws IOException {
        if (host == null) return new SSLHandshakeException("(certificate_unknown) the name of the server is not known");
        if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
        if (tls == 0) throw new SocketException("Socket is closed");
        if (TlsCalls.check(tls, trust.anchors(), host) == 0) return null;
        byte[] certificate = new byte[TlsCalls.certificate(tls, new byte[0])];
        TlsCalls.certificate(tls, certificate);
        return Names.otherName(host, certificate);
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
                    session = new SSLSessionImpl(VERSION, Suites.name(TlsCalls.suite(tls)), host, socket.getPort());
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
        while (true) {
            int code = step();
            flush();
            if (code == 0) return;
            if (code == TlsCalls.WAITS) {
                fill();
            } else if (code == TlsCalls.CHECKS) {
                check();
            } else {
                String alert = Names.alert(code);
                if (alert != null) throw new SSLHandshakeException("Received fatal alert: " + alert);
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
                String alert = Names.alert(count);
                SSLException problem = new SSLException(alert != null ? "Received fatal alert: " + alert : "macOS cannot read the data and gives error " + count);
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
