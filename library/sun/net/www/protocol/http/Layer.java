package sun.net.www.protocol.http;

import java.io.IOException;
import java.net.Socket;

/** What HTTPS puts between a socket and HTTP. Connections with equal ones can use the same link. */
public abstract class Layer {
    /** Not connected. */
    public abstract Socket open() throws IOException;

    /** With what `open` gave, connected now. The caller closes it if this fails. */
    public abstract Socket over(Socket socket, String host, int port) throws IOException;
}
