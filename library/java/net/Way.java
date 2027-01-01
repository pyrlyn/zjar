package java.net;

import java.io.IOException;

/** How a socket gets to the other side. This one goes there itself. */
class Way {
    static final Way DIRECT = new Way();

    /** Returns what the socket is connected to from then on. */
    InetSocketAddress connect(Socket socket, InetSocketAddress to, int timeout) throws IOException {
        if (to.isUnresolved()) throw new UnknownHostException(to.getHostName());
        InetAddress address = to.getAddress();
        if (address.isAnyLocalAddress()) address = InetAddress.getLocalHost();
        socket.connection.connect(address, to.getPort(), timeout);
        return new InetSocketAddress(address, to.getPort());
    }

    /** The program set it before it connected. */
    void option(int option, int value) {}
}
