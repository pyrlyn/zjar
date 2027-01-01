package sun.security.ssl;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketException;
import java.net.SocketOption;
import java.util.List;
import java.util.Set;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;

/** A client. What is not TLS goes to the socket under it. */
public final class SSLSocketImpl extends SSLSocket {
    private static final class In extends InputStream {
        private final Tls tls;

        In(Tls tls) {
            this.tls = tls;
        }

        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
        }

        public int read(byte[] b, int off, int len) throws IOException {
            return tls.read(b, off, len);
        }

        public int available() throws IOException {
            return tls.available();
        }

        public void close() throws IOException {
            tls.close();
        }
    }

    private static final class Out extends OutputStream {
        private final Tls tls;

        Out(Tls tls) {
            this.tls = tls;
        }

        public void write(int b) throws IOException {
            write(new byte[] {(byte) b}, 0, 1);
        }

        public void write(byte[] b, int off, int len) throws IOException {
            tls.write(b, off, len);
        }

        public void close() throws IOException {
            tls.close();
        }
    }

    private final Tls tls;
    private final Socket socket;
    private InputStream in;
    private OutputStream out;

    SSLSocketImpl(Trust trust, Socket socket, String host, boolean closesSocket) {
        this.socket = socket;
        tls = new Tls(trust, socket, host, closesSocket);
        tls.itself = new WeakReference<>(this);
    }

    /** For what the program says about certificates, if only the streams are left. */
    SSLSocketImpl(Tls tls) {
        this.tls = tls;
        socket = tls.socket;
    }

    /** What the server takes certificates to be signed with, during the handshake. */
    List<String> algorithms() {
        return tls.algorithms();
    }

    private void needOpen() throws SocketException {
        if (tls.closed) throw new SocketException("Socket is closed");
        if (!socket.isConnected()) throw new SocketException("Socket is not connected");
    }

    public void connect(SocketAddress endpoint) throws IOException {
        connect(endpoint, 0);
    }

    public void connect(SocketAddress endpoint, int timeout) throws IOException {
        socket.connect(endpoint, timeout);
        tls.host = ((InetSocketAddress) endpoint).getHostString();
    }

    public InputStream getInputStream() throws IOException {
        needOpen();
        if (tls.ended) throw new SocketException("Socket input is already shutdown");
        if (in == null) in = new In(tls);
        return in;
    }

    public OutputStream getOutputStream() throws IOException {
        needOpen();
        if (tls.ended) throw new SocketException("Socket output is already shutdown");
        if (out == null) out = new Out(tls);
        return out;
    }

    void checkName(java.security.cert.X509Certificate one) throws java.security.cert.CertificateException {
        tls.checkName(one);
    }

    public void startHandshake() throws IOException {
        tls.handshake();
    }

    public SSLSession getSession() {
        try {
            tls.handshake();
        } catch (IOException e) {
            return new SSLSessionImpl();
        }
        return tls.session();
    }

    /** Only the thread that makes the handshake could see it. */
    public SSLSession getHandshakeSession() {
        return null;
    }

    /** The name that was asked for, and not what its address looks like. */
    public void nameOfServer(String host) {
        tls.host = host;
    }

    /** What is wrong if the certificate of the server is not for that name, or null. */
    public SSLException otherName(String host) throws IOException {
        return tls.otherName(host);
    }

    public boolean getUseClientMode() {
        return true;
    }

    public String[] getSupportedCipherSuites() {
        return Suites.names();
    }

    public String[] getEnabledCipherSuites() {
        return Suites.names();
    }

    public String[] getSupportedProtocols() {
        return new String[] {"TLSv1.3", "TLSv1.2", "TLSv1.1", "TLSv1", "SSLv3", "SSLv2Hello"};
    }

    public String[] getEnabledProtocols() {
        return tls.protocols.toArray(new String[0]);
    }

    public void setEnabledProtocols(String[] protocols) {
        if (protocols == null) throw new IllegalArgumentException("Protocols cannot be null");
        List<String> known = List.of(getSupportedProtocols());
        for (String one : protocols) {
            if (one == null) throw new IllegalArgumentException("Protocol cannot be null");
            if (!known.contains(one)) throw new IllegalArgumentException("Unsupported protocol" + one);
        }
        tls.protocols = List.of(protocols);
    }

    public SSLParameters getSSLParameters() {
        SSLParameters parameters = super.getSSLParameters();
        parameters.setEndpointIdentificationAlgorithm(tls.identification);
        return parameters;
    }

    public void setSSLParameters(SSLParameters params) {
        super.setSSLParameters(params);
        if (params.getEndpointIdentificationAlgorithm() != null) tls.identification = params.getEndpointIdentificationAlgorithm();
    }

    public void bind(SocketAddress bindpoint) throws IOException {
        socket.bind(bindpoint);
    }

    public InetAddress getInetAddress() {
        return socket.getInetAddress();
    }

    public InetAddress getLocalAddress() {
        return socket.getLocalAddress();
    }

    public int getPort() {
        return socket.getPort();
    }

    public int getLocalPort() {
        return socket.getLocalPort();
    }

    public SocketAddress getRemoteSocketAddress() {
        return socket.getRemoteSocketAddress();
    }

    public SocketAddress getLocalSocketAddress() {
        return socket.getLocalSocketAddress();
    }

    public boolean isConnected() {
        return socket.isConnected();
    }

    public boolean isBound() {
        return socket.isBound();
    }

    public void setTcpNoDelay(boolean on) throws SocketException {
        socket.setTcpNoDelay(on);
    }

    public boolean getTcpNoDelay() throws SocketException {
        return socket.getTcpNoDelay();
    }

    public void setKeepAlive(boolean on) throws SocketException {
        socket.setKeepAlive(on);
    }

    public boolean getKeepAlive() throws SocketException {
        return socket.getKeepAlive();
    }

    public void setTrafficClass(int tc) throws SocketException {
        socket.setTrafficClass(tc);
    }

    public int getTrafficClass() throws SocketException {
        return socket.getTrafficClass();
    }

    public void setReuseAddress(boolean on) throws SocketException {
        socket.setReuseAddress(on);
    }

    public boolean getReuseAddress() throws SocketException {
        return socket.getReuseAddress();
    }

    public void setSoLinger(boolean on, int linger) throws SocketException {
        socket.setSoLinger(on, linger);
    }

    public int getSoLinger() throws SocketException {
        return socket.getSoLinger();
    }

    public void setSoTimeout(int value) throws SocketException {
        socket.setSoTimeout(value);
    }

    public int getSoTimeout() throws SocketException {
        return socket.getSoTimeout();
    }

    public void setSendBufferSize(int value) throws SocketException {
        socket.setSendBufferSize(value);
    }

    public int getSendBufferSize() throws SocketException {
        return socket.getSendBufferSize();
    }

    public void setReceiveBufferSize(int value) throws SocketException {
        socket.setReceiveBufferSize(value);
    }

    public int getReceiveBufferSize() throws SocketException {
        return socket.getReceiveBufferSize();
    }

    public void sendUrgentData(int data) throws SocketException {
        throw new SocketException("This method is not supported by SSLSockets");
    }

    public void setOOBInline(boolean on) throws SocketException {
        throw new SocketException("This method is ineffective, since sending urgent data is not supported by SSLSockets");
    }

    public boolean getOOBInline() throws SocketException {
        throw new SocketException("This method is ineffective, since sending urgent data is not supported by SSLSockets");
    }

    public void close() throws IOException {
        tls.close();
    }

    public boolean isClosed() {
        return tls.closed;
    }

    public void shutdownInput() throws IOException {
        needOpen();
        if (isInputShutdown()) throw new SocketException("Socket input is already shutdown");
        socket.shutdownInput();
    }

    public void shutdownOutput() throws IOException {
        needOpen();
        if (isOutputShutdown()) throw new SocketException("Socket output is already shutdown");
        tls.finish();
    }

    public boolean isInputShutdown() {
        return socket.isInputShutdown();
    }

    public boolean isOutputShutdown() {
        return tls.ended || tls.finished;
    }

    public <T> Socket setOption(SocketOption<T> name, T value) throws IOException {
        socket.setOption(name, value);
        return this;
    }

    public <T> T getOption(SocketOption<T> name) throws IOException {
        return socket.getOption(name);
    }

    public Set<SocketOption<?>> supportedOptions() {
        return socket.supportedOptions();
    }

    public String toString() {
        SSLSession session = tls.session();
        return "SSLSocket[hostname=" + tls.host + ", port=" + getPort() + ", " + (session == null ? new SSLSessionImpl() : session) + "]";
    }
}
