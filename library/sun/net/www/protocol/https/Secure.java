package sun.net.www.protocol.https;

import java.io.IOException;
import java.net.Socket;
import java.net.SocketException;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocketFactory;
import sun.net.www.Handlers;
import sun.net.www.protocol.http.Layer;
import sun.security.ssl.SSLSocketImpl;

final class Secure extends Layer {
    private final SSLSocketFactory factory;
    private final HostnameVerifier verifier;

    Secure(SSLSocketFactory factory, HostnameVerifier verifier) {
        this.factory = factory;
        this.verifier = verifier;
    }

    public boolean equals(Object other) {
        return other instanceof Secure its && factory.equals(its.factory) && verifier.equals(its.verifier);
    }

    public int hashCode() {
        return factory.hashCode();
    }

    public Socket open() throws IOException {
        try {
            return factory.createSocket();
        } catch (SocketException e) {
            // A factory need not know how to do this.
            if (e.getCause() instanceof UnsupportedOperationException) return new Socket();
            throw e;
        }
    }

    public Socket over(Socket socket, String host, int port) throws IOException {
        if (!(socket instanceof SSLSocketImpl)) socket = factory.createSocket(socket, host, port, true);
        // Another one could leave out the check of the name without a word.
        if (!(socket instanceof SSLSocketImpl)) Handlers.stop("HTTPS with sockets of the program");
        SSLSocketImpl secure = (SSLSocketImpl) socket;
        secure.nameOfServer(host);
        boolean usual = verifier.getClass().getName().equals("javax.net.ssl.HttpsURLConnection$DefaultHostnameVerifier");
        if (usual) {
            SSLParameters parameters = secure.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            secure.setSSLParameters(parameters);
        }
        secure.startHandshake();
        if (usual || secure.otherName(host) == null) return secure;
        SSLSession session = secure.getSession();
        if (verifier.verify(host.startsWith("[") ? host.substring(1, host.length() - 1) : host, session)) return secure;
        secure.close();
        session.invalidate();
        throw new IOException("HTTPS hostname wrong:  should be <" + host + ">");
    }
}
