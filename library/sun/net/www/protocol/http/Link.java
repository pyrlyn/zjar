package sun.net.www.protocol.http;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;

/** A connection to a server or a proxy. It is kept for some time after an answer, for the next request. */
final class Link {
    private static final int MOST = 5;
    private static final long KEPT = 5_000_000_000L;
    /** The last one that was used is at the end. */
    private static final List<Link> idle = new ArrayList<>();

    private final String place;
    /** Null for plain HTTP. */
    private final Layer layer;
    /** Goes to the server or the proxy. */
    final Socket below;
    /** The same one, or the one with TLS on it. */
    private Socket socket;
    /** After `secure`. */
    boolean isReady;
    /** Null for plain HTTP. */
    SSLSession session;
    InputStream in;
    OutputStream out;
    private long since;

    private Link(String place, Layer layer, Socket socket) {
        this.place = place;
        this.layer = layer;
        below = socket;
        this.socket = socket;
    }

    private void connect(String host, int port, int timeout, int readTimeout) throws IOException {
        try {
            socket.connect(new InetSocketAddress(host, port), timeout);
            socket.setTcpNoDelay(true);
            timeout(readTimeout);
            in = socket.getInputStream();
            out = new BufferedOutputStream(socket.getOutputStream());
        } catch (IOException | RuntimeException e) {
            close();
            throw e;
        }
    }

    /** What comes next is for this server, which can be behind a proxy. */
    void secure(String host, int port) throws IOException {
        try {
            if (layer != null) {
                socket = layer.over(below, host, port);
                out = new BufferedOutputStream(socket.getOutputStream());
            }
            session = socket instanceof SSLSocket secure ? secure.getSession() : null;
            in = new BufferedInputStream(socket.getInputStream());
            isReady = true;
        } catch (IOException | RuntimeException e) {
            close();
            throw e;
        }
    }

    /** A kept one, if there is one and it may be. A new one is not ready. A SOCKS proxy only changes how the socket gets there. */
    static Link to(String kind, Proxy proxy, String host, int port, int timeout, int readTimeout, boolean kept, Layer layer) throws IOException {
        String place = kind + (proxy.type() == Proxy.Type.SOCKS ? proxy + " to " : "") + host.toLowerCase(Locale.ROOT) + ":" + port;
        Link link = kept ? kept(place, layer) : null;
        if (link != null) return link;
        link = new Link(place, layer, layer == null || proxy.type() == Proxy.Type.SOCKS ? new Socket(proxy) : layer.open());
        link.connect(host, port, timeout, readTimeout);
        return link;
    }

    /** Through a proxy to a server with HTTPS. A new one still has to ask the proxy. */
    static Link through(InetSocketAddress proxy, String far, int timeout, int readTimeout, boolean kept, Layer layer) throws IOException {
        String place = "proxy " + proxy.getHostString().toLowerCase(Locale.ROOT) + ":" + proxy.getPort() + " to " + far.toLowerCase(Locale.ROOT);
        Link link = kept ? kept(place, layer) : null;
        if (link != null) return link;
        link = new Link(place, layer, new Socket(Proxy.NO_PROXY));
        link.connect(proxy.getHostString(), proxy.getPort(), timeout, readTimeout);
        return link;
    }

    private static Link kept(String place, Layer layer) {
        for (Link one = take(place, layer); one != null; one = take(place, layer)) {
            if (one.alive()) return one;
            one.close();
        }
        return null;
    }

    private static Link take(String place, Layer layer) {
        synchronized (idle) {
            long now = System.nanoTime();
            Link found = null;
            for (int i = idle.size() - 1; i >= 0; i--) {
                Link one = idle.get(i);
                if (now - one.since > KEPT) {
                    idle.remove(i);
                    one.close();
                } else if (found == null && one.place.equals(place) && Objects.equals(one.layer, layer)) {
                    idle.remove(i);
                    found = one;
                }
            }
            return found;
        }
    }

    /** A server says nothing before it is asked, so whatever can be read is the end of it. */
    private boolean alive() {
        try {
            timeout(1);
            in.read();
            return false;
        } catch (SocketTimeoutException e) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    void timeout(int timeout) throws IOException {
        socket.setSoTimeout(timeout);
    }

    /** After the end of an answer. */
    void release() {
        synchronized (idle) {
            int same = 0;
            for (Link one : idle) if (one.place.equals(place)) same++;
            if (same < MOST) {
                since = System.nanoTime();
                idle.add(this);
                return;
            }
        }
        close();
    }

    void close() {
        try {
            socket.close();
        } catch (IOException e) {
            // Nobody needs it any more.
        }
    }
}
