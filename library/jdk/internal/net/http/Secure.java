package jdk.internal.net.http;

import java.io.EOFException;
import java.io.IOException;
import java.net.Socket;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLParameters;
import sun.net.www.Handlers;
import sun.security.ssl.SSLSocketImpl;

/** How a client does HTTPS. */
final class Secure {
    final SSLContext context;
    final SSLParameters parameters;

    Secure(SSLContext context, SSLParameters parameters) {
        this.context = context;
        this.parameters = parameters != null ? parameters : context.getDefaultSSLParameters();
    }

    static SSLParameters copy(SSLParameters from) {
        SSLParameters to = new SSLParameters(from.getCipherSuites(), from.getProtocols());
        to.setEndpointIdentificationAlgorithm(from.getEndpointIdentificationAlgorithm());
        return to;
    }

    /** With a socket that is connected. The caller closes it if this fails. */
    SSLSocketImpl over(Socket socket, String host, int port) throws IOException {
        Socket secure = context.getSocketFactory().createSocket(socket, host, port, true);
        // Another one could leave out the check of the name without a word.
        if (!(secure instanceof SSLSocketImpl)) Handlers.stop("HTTPS with sockets of the program");
        SSLSocketImpl its = (SSLSocketImpl) secure;
        SSLParameters all = copy(parameters);
        all.setEndpointIdentificationAlgorithm("HTTPS");
        its.setSSLParameters(all);
        try {
            its.startHandshake();
        } catch (SSLHandshakeException e) {
            // Java says less here than for a socket.
            if (!(e.getCause() instanceof EOFException)) throw e;
            throw new SSLHandshakeException(e.getMessage());
        } catch (SSLException e) {
            if (!"Unsupported or unrecognized SSL message".equals(e.getMessage())) throw e;
            throw new SSLException("Unrecognized SSL message, plaintext connection?");
        }
        return its;
    }
}
