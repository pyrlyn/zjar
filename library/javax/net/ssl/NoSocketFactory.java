package javax.net.ssl;

import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketException;
import java.security.NoSuchAlgorithmException;

/** The factory for everybody if there is no context for it. */
final class NoSocketFactory extends SSLSocketFactory {
    private final NoSuchAlgorithmException cause;

    NoSocketFactory(NoSuchAlgorithmException cause) {
        this.cause = cause;
    }

    private SocketException problem() {
        SocketException problem = new SocketException(cause.toString());
        problem.initCause(cause);
        return problem;
    }

    @Override
    public Socket createSocket() throws SocketException {
        throw problem();
    }

    @Override
    public Socket createSocket(String host, int port) throws SocketException {
        throw problem();
    }

    @Override
    public Socket createSocket(String host, int port, InetAddress localAddress, int localPort) throws SocketException {
        throw problem();
    }

    @Override
    public Socket createSocket(InetAddress address, int port) throws SocketException {
        throw problem();
    }

    @Override
    public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort) throws SocketException {
        throw problem();
    }

    @Override
    public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws SocketException {
        throw problem();
    }

    @Override
    public String[] getDefaultCipherSuites() {
        return new String[0];
    }

    @Override
    public String[] getSupportedCipherSuites() {
        return new String[0];
    }
}
