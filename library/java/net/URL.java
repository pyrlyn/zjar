package java.net;

import java.io.IOException;
import java.io.InputStream;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamException;
import java.io.ObjectStreamField;
import java.io.Serializable;
import java.util.Hashtable;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import jdk.internal.loader.ResourceHandler;
import sun.net.www.Handlers;

public final class URL implements Serializable {
    private static final long serialVersionUID = -7627629688361524110L;

    private static final Map<String, URLStreamHandler> handlers = new Hashtable<>();
    private static URLStreamHandlerFactory factory;

    private String protocol;
    private String host;
    private int port = -1;
    private String file;
    private String query;
    private String authority;
    private String path;
    private String userInfo;
    private String ref;
    private int hash;
    private boolean hashed;
    /** The address of `host`, after someone asked for it. */
    private InetAddress address;
    private boolean asked;
    URLStreamHandler handler;

    public URL(String protocol, String host, int port, String file) throws MalformedURLException {
        this(protocol, host, port, file, null);
    }

    public URL(String protocol, String host, String file) throws MalformedURLException {
        this(protocol, host, -1, file);
    }

    public URL(String protocol, String host, int port, String file, URLStreamHandler handler) throws MalformedURLException {
        protocol = protocol.toLowerCase(Locale.ROOT);
        this.protocol = protocol;
        if (host != null) {
            // An address of IPv6 has its own colons.
            if (host.indexOf(':') >= 0 && !host.startsWith("[")) host = "[" + host + "]";
            this.host = host;
            if (port < -1) throw new MalformedURLException("Invalid port number :" + port);
            String problem = AddressText.problem(host);
            if (problem != null) throw new MalformedURLException(problem);
            this.port = port;
            authority = port == -1 ? host : host + ":" + port;
        }
        int hash = file.indexOf('#');
        if (hash >= 0) {
            ref = file.substring(hash + 1);
            file = file.substring(0, hash);
        }
        int question = file.lastIndexOf('?');
        path = question < 0 ? file : file.substring(0, question);
        if (question >= 0) query = file.substring(question + 1);
        this.file = file;
        this.handler = handler != null ? handler : found(protocol);
    }

    public URL(String spec) throws MalformedURLException {
        this(null, spec);
    }

    public URL(URL context, String spec) throws MalformedURLException {
        this(context, spec, null);
    }

    public URL(URL context, String spec, URLStreamHandler handler) throws MalformedURLException {
        try {
            int start = 0;
            int end = spec.length();
            while (end > 0 && spec.charAt(end - 1) <= ' ') end--;
            while (start < end && spec.charAt(start) <= ' ') start++;
            if (spec.regionMatches(true, start, "url:", 0, 4)) start += 4;
            String named = null;
            int colon = start;
            while (colon < end && ":/#".indexOf(spec.charAt(colon)) < 0) colon++;
            if (colon < end && spec.charAt(colon) == ':' && isProtocol(spec, start, colon)) {
                named = spec.substring(start, colon).toLowerCase(Locale.ROOT);
                start = colon + 1;
            }
            boolean relative = false;
            if (context != null && (named == null || named.equals(context.protocol))) {
                if (handler == null) handler = context.handler;
                // RFC 1808 forbids a name of the same protocol in front of a relative path, but all take it.
                if (named == null || context.path != null && context.path.startsWith("/")) {
                    relative = true;
                    named = context.protocol;
                    authority = context.authority;
                    userInfo = context.userInfo;
                    host = context.host;
                    port = context.port;
                    file = context.file;
                    path = context.path;
                }
            }
            if (named == null) throw new MalformedURLException("no protocol: " + spec);
            protocol = named;
            this.handler = handler != null ? handler : found(named);
            int hash = spec.indexOf('#', start);
            if (hash >= 0) {
                // Without the spaces at the end that were taken off before.
                ref = spec.substring(hash + 1, end);
                end = hash;
            }
            if (relative && start == end) {
                query = context.query;
                if (ref == null) ref = context.ref;
            }
            this.handler.parseURL(this, spec, start, end);
        } catch (MalformedURLException e) {
            throw e;
        } catch (Exception e) {
            MalformedURLException problem = new MalformedURLException(e.getMessage());
            problem.initCause(e);
            throw problem;
        }
    }

    private static boolean isProtocol(String text, int from, int to) {
        if (from == to || !Character.isLetter(text.charAt(from))) return false;
        for (int i = from + 1; i < to; i++) {
            char c = text.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '.' && c != '+' && c != '-') return false;
        }
        return true;
    }

    private static URLStreamHandler found(String protocol) throws MalformedURLException {
        URLStreamHandler handler = handlers.get(protocol);
        if (handler == null) {
            URLStreamHandlerFactory factory = URL.factory;
            if (factory != null) handler = factory.createURLStreamHandler(protocol);
            if (handler == null) handler = Handlers.of(protocol);
            if (handler == null) throw new MalformedURLException("unknown protocol: " + protocol);
            URLStreamHandler other = handlers.putIfAbsent(protocol, handler);
            if (other != null) handler = other;
        }
        return handler;
    }

    /** What a handler found. Null for the authority of one that does not know the word. */
    void set(String protocol, String host, int port, String authority, String userInfo, String path, String query, String ref) {
        this.protocol = protocol;
        this.host = host;
        this.port = port;
        file = query == null ? path : path + "?" + query;
        this.userInfo = userInfo;
        this.path = path;
        this.ref = ref;
        this.query = query;
        this.authority = authority;
        hashed = false;
        asked = false;
        address = null;
    }

    /** The JAR that a resource came from is not there when the program runs. */
    private void needPlace() {
        if (handler instanceof ResourceHandler) Handlers.stop("the address of a resource");
    }

    public String getQuery() {
        return query;
    }

    public String getPath() {
        needPlace();
        return path;
    }

    public String getUserInfo() {
        return userInfo;
    }

    public String getAuthority() {
        return authority;
    }

    public int getPort() {
        return port;
    }

    public int getDefaultPort() {
        return handler.getDefaultPort();
    }

    public String getProtocol() {
        return protocol;
    }

    public String getHost() {
        return host;
    }

    public String getFile() {
        needPlace();
        return file;
    }

    public String getRef() {
        return ref;
    }

    synchronized InetAddress address() {
        if (!asked && host != null && !host.isEmpty()) {
            try {
                address = InetAddress.getByName(host);
            } catch (UnknownHostException | SecurityException e) {
                address = null;
            }
        }
        asked = true;
        return address;
    }

    public boolean equals(Object obj) {
        if (!(obj instanceof URL other)) return false;
        if (handler instanceof ResourceHandler && other.handler instanceof ResourceHandler) return Objects.equals(ref, other.ref) && sameFile(other);
        return handler.equals(this, other);
    }

    public synchronized int hashCode() {
        if (!hashed) {
            hash = handler instanceof ResourceHandler resource ? Long.hashCode(resource.resource) + Objects.hashCode(ref) : handler.hashCode(this);
            hashed = true;
        }
        return hash;
    }

    public boolean sameFile(URL other) {
        if (handler instanceof ResourceHandler resource && other.handler instanceof ResourceHandler another) return resource.resource == another.resource;
        return handler.sameFile(this, other);
    }

    public String toString() {
        return toExternalForm();
    }

    public String toExternalForm() {
        return handler.toExternalForm(this);
    }

    public URI toURI() throws URISyntaxException {
        return new URI(toString());
    }

    public URLConnection openConnection() throws IOException {
        return handler.openConnection(this);
    }

    public URLConnection openConnection(Proxy proxy) throws IOException {
        if (proxy == null) throw new IllegalArgumentException("proxy can not be null");
        return handler.openConnection(this, proxy);
    }

    public final InputStream openStream() throws IOException {
        return openConnection().getInputStream();
    }

    public static void setURLStreamHandlerFactory(URLStreamHandlerFactory fac) {
        synchronized (handlers) {
            if (factory != null) throw new Error("factory already defined");
            handlers.clear();
            factory = fac;
        }
    }

    private static final ObjectStreamField[] serialPersistentFields = {
        new ObjectStreamField("protocol", String.class), new ObjectStreamField("host", String.class), new ObjectStreamField("port", int.class),
        new ObjectStreamField("authority", String.class), new ObjectStreamField("file", String.class), new ObjectStreamField("ref", String.class),
        new ObjectStreamField("hashCode", int.class)
    };

    private synchronized void writeObject(ObjectOutputStream s) throws IOException {
        ObjectOutputStream.PutField fields = s.putFields();
        fields.put("protocol", protocol);
        fields.put("host", host);
        fields.put("port", port);
        fields.put("authority", authority);
        fields.put("file", file);
        fields.put("ref", ref);
        fields.put("hashCode", hashed ? hash : -1);
        s.writeFields();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        ObjectInputStream.GetField fields = s.readFields();
        protocol = (String) fields.get("protocol", null);
        try {
            handler = found(protocol);
        } catch (MalformedURLException e) {
            throw new IOException(e.getMessage());
        }
        host = (String) fields.get("host", null);
        port = fields.get("port", -1);
        authority = (String) fields.get("authority", null);
        file = (String) fields.get("file", null);
        ref = (String) fields.get("ref", null);
        hash = fields.get("hashCode", -1);
        hashed = hash != -1;
        // The streams of old versions do not have it.
        if (authority == null && host != null && !host.isEmpty()) authority = port == -1 ? host : host + ":" + port;
    }

    /** The handler makes the parts that are not in the stream. */
    private Object readResolve() throws ObjectStreamException {
        String text = protocol + ":" + (authority == null || authority.isEmpty() ? "" : "//" + authority) + (file == null ? "" : file) + (ref == null ? "" : "#" + ref);
        try {
            URL url = new URL(text);
            url.hash = hash;
            url.hashed = hashed;
            return url;
        } catch (MalformedURLException e) {
            InvalidObjectException problem = new InvalidObjectException("Malformed URL:  " + text);
            problem.initCause(e);
            throw problem;
        }
    }
}
