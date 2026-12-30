package sun.net.spi;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.util.List;
import java.util.Locale;

/** What the system properties say. */
public class DefaultProxySelector extends ProxySelector {
    /** Those of this computer, which no proxy is asked for. */
    private static final String OWN = "localhost|127.*|[::1]|0.0.0.0|[::0]";

    public List<Proxy> select(URI uri) {
        if (uri == null) throw new IllegalArgumentException("URI can't be null.");
        String protocol = uri.getScheme();
        String host = uri.getHost() == null ? uri.getAuthority() : uri.getHost();
        if (protocol == null || host == null) throw new IllegalArgumentException("protocol = " + protocol + " host = " + host);
        return List.of(proxy(protocol.toLowerCase(Locale.ROOT), host));
    }

    private static Proxy proxy(String protocol, String host) {
        boolean plain = protocol.equals("socket");
        if (!plain && !protocol.equals("http") && !protocol.equals("https") && !protocol.equals("ftp")) return Proxy.NO_PROXY;
        if (matches(System.getProperty(plain ? "socksNonProxyHosts" : protocol.equals("ftp") ? "ftp.nonProxyHosts" : "http.nonProxyHosts"), host)) return Proxy.NO_PROXY;
        if (!plain) {
            int port = port("proxyPort", protocol.equals("https") ? 443 : 80);
            String name = value(protocol + ".proxyHost", null);
            if (name != null) port = port(protocol + ".proxyPort", port);
            else name = value("proxyHost", null);
            if (name != null) return new Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved(name, port));
        }
        String name = value("socksProxyHost", null);
        return name == null ? Proxy.NO_PROXY : new Proxy(Proxy.Type.SOCKS, InetSocketAddress.createUnresolved(name, port("socksProxyPort", 1080)));
    }

    private static String value(String property, String other) {
        String value = System.getProperty(property);
        return value == null || value.isEmpty() ? other : value;
    }

    private static int port(String property, int other) {
        int port = Integer.getInteger(property, 0);
        return port == 0 ? other : port;
    }

    /** An empty list takes away the one of this computer too. */
    private static boolean matches(String list, String host) {
        if (list != null && list.isEmpty()) return false;
        for (String pattern : (list == null ? OWN : list + "|" + OWN).split("\\|")) if (matchesOne(pattern, host)) return true;
        return false;
    }

    /** `*` stands only at the begin or the end. */
    private static boolean matchesOne(String pattern, String host) {
        boolean open = pattern.startsWith("*");
        boolean openEnd = pattern.length() > 1 && pattern.endsWith("*");
        String rest = pattern.substring(open ? 1 : 0, pattern.length() - (openEnd ? 1 : 0)).toLowerCase(Locale.ROOT);
        host = host.toLowerCase(Locale.ROOT);
        if (pattern.isEmpty()) return false;
        if (open) return openEnd ? host.contains(rest) : host.endsWith(rest);
        return openEnd ? host.startsWith(rest) : host.equals(rest);
    }

    public void connectFailed(URI uri, SocketAddress sa, IOException ioe) {
        if (uri == null || sa == null || ioe == null) throw new IllegalArgumentException("Arguments can't be null.");
    }
}
