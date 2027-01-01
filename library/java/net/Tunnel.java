package java.net;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import sun.net.www.protocol.http.HttpURLConnection;

/** Through an HTTP proxy. Each try has a new connection, which gets the options that the program set. */
final class Tunnel extends Way {
    private final Proxy proxy;
    private final List<int[]> options = new ArrayList<>();

    Tunnel(Proxy proxy) {
        this.proxy = proxy;
    }

    @Override
    void option(int option, int value) {
        options.add(new int[] {option, value});
    }

    @Override
    InetSocketAddress connect(Socket socket, InetSocketAddress to, int timeout) throws IOException {
        Socket found;
        try {
            found = HttpURLConnection.tunnel(proxy, to.isUnresolved() ? to.getHostString() : to.getAddress().getHostAddress(), to.getPort(), timeout);
        } catch (RuntimeException | Error e) {
            throw new InternalError("Should not reach here", new InvocationTargetException(e));
        }
        Connection old = socket.connection;
        for (int[] one : options) found.connection.setOption(one[0], one[1]);
        found.connection.timeout = old.timeout;
        if (old.closed) {
            found.close();
            throw new SocketException("Socket closed");
        }
        old.close();
        socket.connection = found.connection;
        return found.other;
    }
}
