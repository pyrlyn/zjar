package jdk.internal.net.http;

import java.io.BufferedInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.ProtocolException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpHeaders;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import javax.net.ssl.SSLSession;
import sun.security.ssl.SSLSocketImpl;

/** A connection to a server or a proxy. It is kept after an answer, for the next request of the same client. */
final class Wire {
    private static final int MOST = 50;
    private static final long KEPT = 1_200_000_000_000L;
    /** Those of all clients, so that a client that is gone leaves no more than these. The last one that was used is at the end. */
    private static final List<Wire> idle = new ArrayList<>();

    /** Whose it is and where it leads. */
    private final String place;
    private final Socket socket;
    private InputStream in;
    private OutputStream out;
    /** Null for plain HTTP. */
    SSLSession session;
    boolean connected;
    /** Whether anything of an answer has come. */
    boolean heard;
    private long since;

    Wire(String place) {
        this.place = place;
        socket = new Socket();
    }

    /** `limit` is in milliseconds, or 0. */
    void connect(String host, int port, int limit) throws IOException {
        InetSocketAddress address = new InetSocketAddress(host, port);
        if (address.isUnresolved()) throw refused(new UnresolvedAddressException());
        try {
            socket.connect(address, limit);
        } catch (SocketTimeoutException e) {
            throw late();
        } catch (IOException e) {
            throw refused(new ClosedChannelException());
        }
        socket.setTcpNoDelay(true);
        in = new BufferedInputStream(socket.getInputStream(), 16384);
        out = socket.getOutputStream();
    }

    private static IOException refused(Exception cause) {
        ConnectException e = new ConnectException();
        e.initCause(cause);
        return e;
    }

    static IOException late() {
        HttpConnectTimeoutException e = new HttpConnectTimeoutException("HTTP connect timed out");
        e.initCause(new ConnectException("HTTP connect timed out"));
        return e;
    }

    void secure(Secure secure, String host, int port, int limit) throws IOException {
        try {
            socket.setSoTimeout(limit);
            SSLSocketImpl over = secure.over(socket, host, port);
            socket.setSoTimeout(0);
            session = over.getSession();
            in = new BufferedInputStream(over.getInputStream(), 16384);
            out = over.getOutputStream();
        } catch (SocketTimeoutException e) {
            throw late();
        }
    }

    /** One that was kept, or null. */
    static Wire kept(String place) {
        for (Wire one = take(place); one != null; one = take(place)) {
            if (one.alive()) return one;
            one.close();
        }
        return null;
    }

    private static Wire take(String place) {
        synchronized (idle) {
            long now = System.nanoTime();
            Wire found = null;
            for (int i = idle.size() - 1; i >= 0; i--) {
                Wire one = idle.get(i);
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
            socket.setSoTimeout(1);
            in.read();
            return false;
        } catch (SocketTimeoutException e) {
            try {
                socket.setSoTimeout(0);
                return true;
            } catch (IOException other) {
                return false;
            }
        } catch (IOException e) {
            return false;
        }
    }

    /** After the end of an answer. */
    void release() {
        Wire first = null;
        heard = false;
        since = System.nanoTime();
        synchronized (idle) {
            idle.add(this);
            if (idle.size() > MOST) first = idle.remove(0);
        }
        if (first != null) first.close();
    }

    void close() {
        try {
            socket.close();
        } catch (IOException e) {
            // Nobody needs it any more.
        }
    }

    void write(byte[] bytes, int length) throws IOException {
        out.write(bytes, 0, length);
    }

    private int next() throws IOException {
        int c = in.read();
        if (c >= 0) heard = true;
        return c;
    }

    private static IOException ended(String what) {
        return new IOException(what, new EOFException("EOF reached while reading"));
    }

    private static IOException cut(String part, String seen, String state) {
        return ended("parsing HTTP/1.1 " + part + ", receiving [" + seen + "], parser state [" + state + "]");
    }

    /** The first line of an answer and its fields. Of these, those that a server says before the real answer are for the caller. */
    Answer head() throws IOException {
        StringBuilder text = new StringBuilder();
        for (int c = next(); c != '\n'; c = next()) {
            if (c < 0) {
                if (text.length() == 0) throw ended("HTTP/1.1 header parser received no bytes");
                boolean cr = text.charAt(text.length() - 1) == '\r';
                throw cut("status line", cr ? text.substring(0, text.length() - 1) : text.toString(), cr ? "STATUS_LINE_FOUND_CR" : "STATUS_LINE");
            }
            text.append((char) c);
        }
        if (text.length() > 0 && text.charAt(text.length() - 1) == '\r') text.setLength(text.length() - 1);
        String line = text.toString();
        int status = status(line);
        HttpHeaders headers = fields();
        String connection = String.join(",", headers.allValues("connection")).toLowerCase(Locale.ROOT);
        return new Answer(status, headers, line.startsWith("HTTP/1.1") ? !connection.contains("close") : connection.contains("keep-alive"), session);
    }

    private static int status(String line) throws IOException {
        boolean good = (line.startsWith("HTTP/1.1 ") || line.startsWith("HTTP/1.0 ")) && line.length() >= 12 && (line.length() == 12 || line.charAt(12) == ' ');
        for (int i = 9; good && i < 12; i++) good = line.charAt(i) >= '0' && line.charAt(i) <= '9';
        if (!good || line.charAt(9) == '0') throw new ProtocolException("Invalid status line: \"" + line + "\"");
        return Integer.parseInt(line.substring(9, 12));
    }

    private HttpHeaders fields() throws IOException {
        Map<String, List<String>> all = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        // The field that may go on in the next line.
        StringBuilder field = new StringBuilder();
        StringBuilder line = new StringBuilder();
        for (boolean first = true;; first = false) {
            line.setLength(0);
            for (int c = next(); c != '\n'; c = next()) {
                if (c < 0) throw cutFields(first, field.toString(), line.toString());
                line.append((char) c);
            }
            if (line.length() > 0 && line.charAt(line.length() - 1) == '\r') line.setLength(line.length() - 1);
            if (line.length() > 0 && !first && (line.charAt(0) == ' ' || line.charAt(0) == '\t')) {
                field.append(' ').append(line.toString().trim());
                continue;
            }
            add(all, field.toString());
            field.setLength(0);
            if (line.length() == 0) return HttpHeaders.of(all, (name, value) -> true);
            field.append(line);
        }
    }

    private static IOException cutFields(boolean first, String field, String line) {
        boolean cr = line.endsWith("\r");
        if (first && line.isEmpty()) return cut("status line", "", "STATUS_LINE_END");
        if (first && line.equals("\r")) return cut("status line", "", "STATUS_LINE_END_CR");
        if (line.equals("\r")) return cut("header", "", "HEADER_FOUND_CR_LF_CR");
        boolean more = line.isEmpty() || line.charAt(0) == ' ' || line.charAt(0) == '\t';
        String at = more ? field : line;
        int colon = at.indexOf(':');
        return cut("header", colon < 0 ? cr ? at.substring(0, at.length() - 1) : at : at.substring(0, colon) + ":...", line.isEmpty() ? "HEADER_FOUND_CR_LF" : cr ? "HEADER_FOUND_CR" : "HEADER");
    }

    private static void add(Map<String, List<String>> all, String field) throws IOException {
        int colon = field.indexOf(':');
        // Java leaves out a line that has no name.
        if (colon <= 0) return;
        String name = field.substring(0, colon);
        if (!HttpRequestBuilderImpl.token(name)) throw new ProtocolException("Invalid header name \"" + name + "\"");
        all.computeIfAbsent(name.toLowerCase(Locale.US), key -> new ArrayList<>()).add(field.substring(colon + 1).trim());
    }

    /** The body of an answer, in parts. */
    final class Body {
        private static final int FIXED = 0;
        private static final int CHUNKS = 1;
        private static final int ALL = 2;

        private final int kind;
        private final long length;
        /** Of all of it, or of the chunk. */
        private long left;
        private boolean first = true;
        private boolean ended;

        Body(HttpHeaders headers, boolean none) {
            long length = none ? 0 : headers.firstValueAsLong("content-length").orElse(-1);
            kind = none || length != -1 ? FIXED : headers.firstValue("transfer-encoding").orElse("").equalsIgnoreCase("chunked") ? CHUNKS : ALL;
            this.length = length;
            if (kind == FIXED) left = length;
            ended = length == 0;
        }

        /** Whether it is known that nothing more comes. */
        boolean ended() {
            return ended;
        }

        /** Whether the connection is at the start of the next answer after this. */
        boolean exact() {
            return kind != ALL;
        }

        /** Some bytes, or null at the end. */
        byte[] next() throws IOException {
            if (ended) return null;
            if (kind == CHUNKS && left == 0) {
                left = size();
                if (left == 0) {
                    end("CR expected", "LF expected", "READING_LENGTH");
                    ended = true;
                    return null;
                }
            }
            byte[] bytes = new byte[kind == ALL || left < 0 ? 16384 : (int) Math.min(left, 16384)];
            int count = in.read(bytes, 0, bytes.length);
            if (count < 0) {
                ended = true;
                if (kind == ALL) return null;
                throw kind == CHUNKS ? cutChunk("READING_DATA") : Wire.ended("fixed content-length: " + length + ", bytes received: " + (length < 0 ? 0 : length - left));
            }
            if (kind != ALL && left > 0) {
                left -= count;
                if (left == 0 && kind == FIXED) ended = true;
                if (left == 0 && kind == CHUNKS) end("CR expected", "LF expected", "READING_DATA");
            }
            return count == bytes.length ? bytes : java.util.Arrays.copyOf(bytes, count);
        }

        private IOException cutChunk(String state) {
            return Wire.ended("chunked transfer encoding, state: " + state);
        }

        private int in(String state) throws IOException {
            int c = in.read();
            if (c < 0) throw cutChunk(state);
            return c;
        }

        private void end(String cr, String lf, String state) throws IOException {
            if (in(state) != '\r') throw new ProtocolException(cr);
            if (in(state) != '\n') throw new ProtocolException(lf);
        }

        /** What is after the digits means nothing. */
        private long size() throws IOException {
            long size = 0;
            int digits = 0;
            boolean more = false;
            for (int c = in("READING_LENGTH"); c != '\r'; c = in("READING_LENGTH")) {
                if (more) continue;
                int digit = Character.digit(c, 16);
                if (digit < 0) {
                    if (digits == 0 || c != ';' && c != ' ' && c != '\t' && c != '\n') throw new IOException("Illegal character in chunk size: " + c);
                    more = true;
                    continue;
                }
                size = size * 16 + digit;
                digits++;
                if (size > Integer.MAX_VALUE) throw new ProtocolException("chunk length too big: " + size);
            }
            if (in("READING_LENGTH") != '\n') throw new IOException("invalid chunk header");
            if (digits == 0) throw new ProtocolException("Chunk header doesn't contain any digits");
            return size;
        }
    }
}
