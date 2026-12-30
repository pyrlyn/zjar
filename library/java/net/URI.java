package java.net;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;

public final class URI implements Comparable<URI>, Serializable {
    static final long serialVersionUID = -6052424284110960213L;

    private transient String scheme;
    private transient String specific;
    private transient String authority;
    private transient String userInfo;
    private transient String host;
    private transient int port;
    private transient String path;
    private transient String query;
    private transient String fragment;
    private String string;

    private URI(UriParser parsed, String input) {
        take(parsed);
        string = input;
    }

    private void take(UriParser parsed) {
        scheme = parsed.scheme;
        specific = parsed.specific;
        authority = parsed.authority;
        userInfo = parsed.user;
        host = parsed.host;
        port = parsed.port;
        path = parsed.path;
        query = parsed.query;
        fragment = parsed.fragment;
    }

    /** One that is made of parts of others. */
    private URI(String scheme, URI server, String path, String query, String fragment) {
        this.scheme = scheme;
        authority = server.authority;
        userInfo = server.userInfo;
        host = server.host;
        port = server.port;
        this.path = path;
        this.query = query;
        this.fragment = fragment;
        StringBuilder text = new StringBuilder();
        if (host != null) {
            // Without the colon of a port that is not there.
            text.append("//");
            if (userInfo != null) text.append(userInfo).append('@');
            text.append(host);
            if (port != -1) text.append(':').append(port);
        } else if (authority != null) {
            text.append("//").append(authority);
        }
        if (path != null) text.append(path);
        if (query != null) text.append('?').append(query);
        specific = text.toString();
        text.setLength(0);
        if (scheme != null) text.append(scheme).append(':');
        text.append(specific);
        if (fragment != null) text.append('#').append(fragment);
        string = text.toString();
    }

    private static UriParser parsed(String text, boolean server) throws URISyntaxException {
        UriParser parser = new UriParser(text);
        parser.parse(server);
        return parser;
    }

    public URI(String str) throws URISyntaxException {
        this(parsed(str, false), str);
    }

    private URI(String text, boolean server) throws URISyntaxException {
        this(parsed(text, server), text);
    }

    public URI(String scheme, String userInfo, String host, int port, String path, String query, String fragment) throws URISyntaxException {
        this(join(scheme, null, null, userInfo, host, port, path, query, fragment), true);
    }

    public URI(String scheme, String authority, String path, String query, String fragment) throws URISyntaxException {
        this(join(scheme, null, authority, null, null, -1, path, query, fragment), false);
    }

    public URI(String scheme, String host, String path, String fragment) throws URISyntaxException {
        this(scheme, null, host, -1, path, null, fragment);
    }

    public URI(String scheme, String ssp, String fragment) throws URISyntaxException {
        this(join(scheme, ssp, null, null, null, -1, null, null, fragment), false);
    }

    public static URI create(String str) {
        try {
            return new URI(str);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    private static String join(String scheme, String specific, String authority, String user, String host, int port, String path, String query, String fragment) throws URISyntaxException {
        StringBuilder text = new StringBuilder();
        if (scheme != null) text.append(scheme).append(':');
        if (specific != null) {
            boolean address = specific.startsWith("//[");
            // Java leaves the part out if the brackets have no address.
            if (!address || specific.indexOf(']') >= 0 && specific.indexOf(':') >= 0) appendWithAddress(text, specific, address, UriText.ANY);
        } else {
            if (host != null) {
                text.append("//");
                if (user != null) text.append(UriText.quote(user, UriText.USER)).append('@');
                boolean brackets = host.indexOf(':') >= 0 && !host.startsWith("[") && !host.endsWith("]");
                if (brackets) text.append('[');
                text.append(host);
                if (brackets) text.append(']');
                if (port != -1) text.append(':').append(port);
            } else if (authority != null) {
                text.append("//");
                appendWithAddress(text, authority, authority.startsWith("["), UriText.SERVER);
            }
            if (path != null) text.append(UriText.quote(path, UriText.PATH));
            if (query != null) text.append('?').append(UriText.quote(query, UriText.ANY));
        }
        if (fragment != null) text.append('#').append(UriText.quote(fragment, UriText.ANY));
        String made = text.toString();
        if (scheme != null && path != null && !path.isEmpty() && path.charAt(0) != '/')
            throw new URISyntaxException(made, "Relative path in absolute URI");
        return made;
    }

    /** Leaves an address in brackets at the start as it is. */
    private static void appendWithAddress(StringBuilder to, String text, boolean address, int allowed) {
        int end = address ? text.indexOf(']') : -1;
        if (end < 0 || text.indexOf(':') < 0) {
            to.append(UriText.quote(text, allowed));
            return;
        }
        to.append(text, 0, end + 1).append(UriText.quote(text.substring(end + 1), allowed));
    }

    public URI parseServerAuthority() throws URISyntaxException {
        return host != null || authority == null ? this : new URI(toString(), true);
    }

    public URI normalize() {
        if (isOpaque() || path.isEmpty()) return this;
        String normal = UriPath.normalize(path);
        return normal.equals(path) ? this : new URI(scheme, this, normal, query, fragment);
    }

    public URI resolve(URI uri) {
        if (uri.isOpaque() || isOpaque()) return uri;
        if (uri.scheme == null && uri.authority == null && uri.path.isEmpty() && uri.fragment != null && uri.query == null) {
            if (fragment != null && uri.fragment.equals(fragment)) return this;
            return new URI(scheme, this, path, query, uri.fragment);
        }
        if (uri.scheme != null) return uri;
        if (uri.authority != null) return new URI(scheme, uri, uri.path, uri.query, uri.fragment);
        String to = uri.path.startsWith("/") ? uri.path : UriPath.resolve(path, uri.path, isAbsolute());
        return new URI(scheme, this, to, uri.query, uri.fragment);
    }

    public URI resolve(String str) {
        return resolve(create(str));
    }

    public URI relativize(URI uri) {
        if (uri.isOpaque() || isOpaque()) return uri;
        if (!UriText.sameIgnoringCase(scheme, uri.scheme) || !UriText.same(authority, uri.authority)) return uri;
        String base = UriPath.normalize(path);
        String to = UriPath.normalize(uri.path);
        if (!base.equals(to)) {
            if (!base.endsWith("/")) base += "/";
            if (!to.startsWith(base)) return uri;
        }
        return new URI(null, NOWHERE, to.substring(base.length()), uri.query, uri.fragment);
    }

    private static final URI NOWHERE = create("");

    public String getScheme() {
        return scheme;
    }

    public URL toURL() throws MalformedURLException {
        if (!isAbsolute()) throw new IllegalArgumentException("URI is not absolute");
        return new URL(toString());
    }

    public boolean isAbsolute() {
        return scheme != null;
    }

    public boolean isOpaque() {
        return path == null;
    }

    public String getRawSchemeSpecificPart() {
        return specific;
    }

    public String getSchemeSpecificPart() {
        return UriText.decode(specific, true);
    }

    public String getRawAuthority() {
        return authority;
    }

    public String getAuthority() {
        return UriText.decode(authority, true);
    }

    public String getRawUserInfo() {
        return userInfo;
    }

    public String getUserInfo() {
        return UriText.decode(userInfo, true);
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getRawPath() {
        return path;
    }

    public String getPath() {
        return UriText.decode(path, true);
    }

    public String getRawQuery() {
        return query;
    }

    public String getQuery() {
        return UriText.decode(query, false);
    }

    public String getRawFragment() {
        return fragment;
    }

    public String getFragment() {
        return UriText.decode(fragment, false);
    }

    public boolean equals(Object ob) {
        if (ob == this) return true;
        if (!(ob instanceof URI)) return false;
        URI other = (URI) ob;
        if (isOpaque() != other.isOpaque() || !UriText.sameIgnoringCase(scheme, other.scheme) || !UriText.same(fragment, other.fragment)) return false;
        if (isOpaque()) return UriText.same(specific, other.specific);
        if (!UriText.same(path, other.path) || !UriText.same(query, other.query)) return false;
        if (host != null && other.host != null) return UriText.same(userInfo, other.userInfo) && UriText.sameIgnoringCase(host, other.host) && port == other.port;
        return UriText.same(authority, other.authority);
    }

    public int hashCode() {
        int hash = UriText.hash(UriText.hashIgnoringCase(0, scheme), fragment);
        if (isOpaque()) return UriText.hash(hash, specific);
        hash = UriText.hash(UriText.hash(hash, path), query);
        if (host == null) return UriText.hash(hash, authority);
        return UriText.hashIgnoringCase(UriText.hash(hash, userInfo), host) + 1949 * port;
    }

    public int compareTo(URI that) {
        int order = UriText.compareIgnoringCase(scheme, that.scheme);
        if (order != 0) return order;
        if (isOpaque() != that.isOpaque()) return isOpaque() ? 1 : -1;
        if (isOpaque()) {
            order = UriText.compare(specific, that.specific);
            return order != 0 ? order : UriText.compare(fragment, that.fragment);
        }
        if (host != null && that.host != null) {
            order = UriText.compare(userInfo, that.userInfo);
            if (order == 0) order = UriText.compareIgnoringCase(host, that.host);
            if (order == 0) order = port - that.port;
        } else {
            order = UriText.compare(authority, that.authority);
        }
        if (order == 0) order = UriText.compare(path, that.path);
        if (order == 0) order = UriText.compare(query, that.query);
        return order != 0 ? order : UriText.compare(fragment, that.fragment);
    }

    public String toString() {
        return string;
    }

    public String toASCIIString() {
        return UriText.ascii(string);
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        try {
            take(parsed(string, false));
        } catch (URISyntaxException e) {
            InvalidObjectException problem = new InvalidObjectException("Invalid URI");
            problem.initCause(e);
            throw problem;
        }
    }
}
