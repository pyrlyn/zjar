package sun.security.ssl;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketException;
import java.net.UnknownHostException;
import javax.net.ssl.SSLSocketFactory;

public final class SSLSocketFactoryImpl extends SSLSocketFactory {
    private final Trust trust;

    public SSLSocketFactoryImpl(Trust trust) {
        this.trust = trust;
    }

    public Socket createSocket() {
        return new SSLSocketImpl(trust, new Socket(), null, true);
    }

    public Socket createSocket(String host, int port) throws IOException, UnknownHostException {
        return new SSLSocketImpl(trust, new Socket(host, port), host, true);
    }

    public Socket createSocket(String host, int port, InetAddress localAddress, int localPort) throws IOException {
        return new SSLSocketImpl(trust, new Socket(host, port, localAddress, localPort), host, true);
    }

    public Socket createSocket(InetAddress address, int port) throws IOException {
        return new SSLSocketImpl(trust, new Socket(address, port), null, true);
    }

    public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort) throws IOException {
        return new SSLSocketImpl(trust, new Socket(address, port, localAddress, localPort), null, true);
    }

    public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
        if (!s.isConnected()) throw new SocketException("Underlying socket is not connected");
        return new SSLSocketImpl(trust, s, host, autoClose);
    }

    public String[] getDefaultCipherSuites() {
        return Suites.names();
    }

    public String[] getSupportedCipherSuites() {
        return Suites.names();
    }
}
