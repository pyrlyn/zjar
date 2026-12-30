package sun.net.www.protocol.http;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.List;

/** A connection to a server or a proxy. It is kept for some time after an answer, for the next request. */
final class Link {
    private static final int MOST = 5;
    private static final long KEPT = 5_000_000_000L;
    /** The last one that was used is at the end. */
    private static final List<Link> idle = new ArrayList<>();

    private final String place;
    private final Socket socket = new Socket();
    final InputStream in;
    final OutputStream out;
    private long since;

    private Link(String place, InetSocketAddress to, int timeout) throws IOException {
        this.place = place;
        try {
            socket.connect(to, timeout);
            socket.setTcpNoDelay(true);
            in = new BufferedInputStream(socket.getInputStream());
            out = new BufferedOutputStream(socket.getOutputStream());
        } catch (IOException | RuntimeException e) {
            socket.close();
            throw e;
        }
    }

    /** A kept one, if there is one and it may be. */
    static Link to(String kind, String host, int port, int timeout, boolean kept) throws IOException {
        String place = kind + host.toLowerCase(java.util.Locale.ROOT) + ":" + port;
        for (Link one = kept ? take(place) : null; one != null; one = take(place)) {
            if (one.alive()) return one;
            one.close();
        }
        return new Link(place, new InetSocketAddress(host, port), timeout);
    }

    private static Link take(String place) {
        synchronized (idle) {
            long now = System.nanoTime();
            Link found = null;
            for (int i = idle.size() - 1; i >= 0; i--) {
                Link one = idle.get(i);
                if (now - one.since > KEPT) {
                    idle.remove(i);
                    one.close();
                } else if (found == null && one.place.equals(place)) {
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
