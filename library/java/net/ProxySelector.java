package java.net;

import java.io.IOException;
import java.util.List;
import sun.net.spi.DefaultProxySelector;

public abstract class ProxySelector {
    private static final class One extends ProxySelector {
        private final List<Proxy> proxy;

        One(InetSocketAddress address) {
            proxy = List.of(address == null ? Proxy.NO_PROXY : new Proxy(Proxy.Type.HTTP, address));
        }

        public List<Proxy> select(URI uri) {
            return uri.getScheme().equalsIgnoreCase("http") || uri.getScheme().equalsIgnoreCase("https") ? proxy : List.of(Proxy.NO_PROXY);
        }

        public void connectFailed(URI uri, SocketAddress sa, IOException e) {}
    }

    private static ProxySelector all = new DefaultProxySelector();

    public ProxySelector() {}

    public static synchronized ProxySelector getDefault() {
        return all;
    }

    public static synchronized void setDefault(ProxySelector ps) {
        all = ps;
    }

    public abstract List<Proxy> select(URI uri);

    public abstract void connectFailed(URI uri, SocketAddress sa, IOException ioe);

    public static ProxySelector of(InetSocketAddress proxyAddress) {
        return new One(proxyAddress);
    }
}
