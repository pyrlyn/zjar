package java.net;

import java.io.IOException;
import java.util.Locale;
import java.util.Objects;

public abstract class URLStreamHandler {
    public URLStreamHandler() {}

    protected abstract URLConnection openConnection(URL u) throws IOException;

    protected URLConnection openConnection(URL u, Proxy p) throws IOException {
        throw new UnsupportedOperationException("Method not implemented.");
    }

    protected void parseURL(URL u, String spec, int start, int limit) {
        String authority = u.getAuthority();
        String user = u.getUserInfo();
        String host = u.getHost();
        int port = u.getPort();
        String path = u.getPath();
        String query = u.getQuery();
        boolean onlyQuery = false;
        if (start < limit) {
            int question = spec.indexOf('?');
            onlyQuery = question == start;
            if (question >= 0 && question < limit) {
                query = spec.substring(question + 1, limit);
                limit = question;
                spec = spec.substring(0, question);
            }
        }
        // Four slashes are the name of a computer in a path of Windows.
        if (start <= limit - 2 && spec.startsWith("//", start) && !(start <= limit - 4 && spec.startsWith("////", start))) {
            start += 2;
            int slash = spec.indexOf('/', start);
            int end = slash >= 0 && slash < limit ? slash : limit;
            authority = spec.substring(start, end);
            int at = authority.indexOf('@');
            boolean one = at == authority.lastIndexOf('@');
            user = at >= 0 && one ? authority.substring(0, at) : null;
            if (!one) {
                // The port stays that of the other address, as in Java.
                host = "";
            } else {
                port = -1;
                String server = authority.substring(at + 1);
                int colon = server.indexOf(':');
                if (server.startsWith("[")) {
                    int bracket = server.indexOf(']');
                    if (bracket <= 2) throw new IllegalArgumentException("Invalid authority field: " + authority);
                    if (!AddressText.isVersion6(server.substring(1, bracket))) throw new IllegalArgumentException("Invalid host: " + server.substring(0, bracket + 1));
                    colon = bracket + 1;
                    if (colon == server.length()) colon = -1;
                    else if (server.charAt(colon) != ':') throw new IllegalArgumentException("Invalid authority field: " + authority);
                }
                host = colon < 0 ? server : server.substring(0, colon);
                if (colon >= 0 && colon + 1 < server.length()) port = Integer.parseInt(server, colon + 1, server.length(), 10);
            }
            if (port < -1) throw new IllegalArgumentException("Invalid port number :" + port);
            start = end;
            if (!authority.isEmpty()) path = "";
        }
        if (host == null) host = "";
        String problem = AddressText.problem(host);
        if (problem != null) throw new IllegalArgumentException(problem);
        String last = authority == null ? "" : "/";
        if (start < limit) {
            String rest = spec.substring(start, limit);
            if (rest.charAt(0) == '/') {
                path = rest;
            } else if (path == null || path.isEmpty()) {
                path = last + rest;
            } else {
                int slash = path.lastIndexOf('/');
                // Only here Java takes the dots away.
                path = withoutDots(path.substring(0, slash + 1) + (slash < 0 ? last : "") + rest);
            }
        } else if (onlyQuery && path != null) {
            path = path.substring(0, Math.max(path.lastIndexOf('/'), 0)) + "/";
        }
        setURL(u, u.getProtocol(), host, port, authority, user, path == null ? "" : path, query, u.getRef());
    }

    /** Without `.` and `..` where they are not needed. The oldest description of an address says less than Java does. */
    private static String withoutDots(String path) {
        StringBuilder kept = new StringBuilder(path.length());
        int from = 0;
        while (true) {
            // From one slash to the next.
            int to = path.indexOf('/', from + 1);
            if (to < 0) break;
            String part = path.substring(from, to);
            if (part.equals("/..")) {
                int before = kept.lastIndexOf("/");
                if (before > 0 || before == 0 && !kept.toString().equals("/..")) kept.setLength(before);
                else kept.append(part);
            } else if (!part.equals("/.")) {
                kept.append(part);
            }
            from = to;
        }
        path = kept.append(path, from, path.length()).toString();
        while (path.endsWith("/..")) {
            int first = path.indexOf("/..");
            int before = first == 0 ? -1 : path.lastIndexOf('/', first - 1);
            if (before < 0) break;
            path = path.substring(0, before + 1);
        }
        if (path.startsWith("./") && path.length() > 2) path = path.substring(2);
        return path.endsWith("/.") ? path.substring(0, path.length() - 1) : path;
    }

    protected int getDefaultPort() {
        return -1;
    }

    protected boolean equals(URL u1, URL u2) {
        return Objects.equals(u1.getRef(), u2.getRef()) && sameFile(u1, u2);
    }

    private static int port(URL u) {
        return u.getPort() != -1 ? u.getPort() : u.handler.getDefaultPort();
    }

    protected int hashCode(URL u) {
        int hash = Objects.hashCode(u.getProtocol());
        InetAddress address = getHostAddress(u);
        if (address != null) hash += address.hashCode();
        else if (u.getHost() != null) hash += u.getHost().toLowerCase(Locale.ROOT).hashCode();
        String file = u.getFile();
        if (file != null) hash += file.hashCode();
        hash += u.getPort() == -1 ? getDefaultPort() : u.getPort();
        return hash + Objects.hashCode(u.getRef());
    }

    protected boolean sameFile(URL u1, URL u2) {
        String protocol = u1.getProtocol();
        String other = u2.getProtocol();
        if (protocol != other && (protocol == null || !protocol.equalsIgnoreCase(other))) return false;
        return Objects.equals(u1.getFile(), u2.getFile()) && port(u1) == port(u2) && hostsEqual(u1, u2);
    }

    protected InetAddress getHostAddress(URL u) {
        return u.address();
    }

    protected boolean hostsEqual(URL u1, URL u2) {
        InetAddress address = getHostAddress(u1);
        InetAddress other = getHostAddress(u2);
        if (address != null && other != null) return address.equals(other);
        if (u1.getHost() != null && u2.getHost() != null) return u1.getHost().equalsIgnoreCase(u2.getHost());
        return u1.getHost() == null && u2.getHost() == null;
    }

    protected String toExternalForm(URL u) {
        StringBuilder text = new StringBuilder().append(u.getProtocol()).append(':');
        String authority = u.getAuthority();
        if (authority != null && !authority.isEmpty()) text.append("//").append(authority);
        if (u.getPath() != null) text.append(u.getPath());
        if (u.getQuery() != null) text.append('?').append(u.getQuery());
        if (u.getRef() != null) text.append('#').append(u.getRef());
        return text.toString();
    }

    protected void setURL(URL u, String protocol, String host, int port, String authority, String userInfo, String path, String query, String ref) {
        if (this != u.handler) throw new SecurityException("handler for url different from this handler");
        u.set(protocol, host, port, authority, userInfo, path, query, ref);
    }

    @Deprecated
    protected void setURL(URL u, String protocol, String host, int port, String file, String ref) {
        String authority = null;
        String user = null;
        if (host != null && !host.isEmpty()) {
            authority = port == -1 ? host : host + ":" + port;
            int at = host.lastIndexOf('@');
            if (at >= 0) {
                user = host.substring(0, at);
                host = host.substring(at + 1);
            }
        }
        String query = null;
        String path = file;
        if (file != null) {
            int question = file.lastIndexOf('?');
            if (question >= 0) {
                query = file.substring(question + 1);
                path = file.substring(0, question);
            }
        }
        setURL(u, protocol, host, port, authority, user, path, query, ref);
    }
}
