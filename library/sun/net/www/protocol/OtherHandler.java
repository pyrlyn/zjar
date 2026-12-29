package sun.net.www.protocol;

import java.io.IOException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;

/** Of a protocol that zjar has only the addresses of. */
class OtherHandler extends URLStreamHandler {
    private final int port;

    OtherHandler(int port) {
        this.port = port;
    }

    protected int getDefaultPort() {
        return port;
    }

    protected URLConnection openConnection(URL u) throws IOException {
        Handlers.stop("a connection with " + u.getProtocol());
        return null;
    }
}
