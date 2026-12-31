package sun.security.ssl;

import java.util.HashMap;
import java.util.Map;
import javax.net.ssl.SSLSession;

final class SSLSessionImpl implements SSLSession {
    private static int made;

    private final long created = System.currentTimeMillis();
    private final byte[] id = new byte[32];
    private final String protocol;
    private final String suite;
    private final String host;
    private final int port;
    private final Map<String, Object> values = new HashMap<>();
    private boolean valid;

    /** The one before there is a handshake, or after it failed. */
    SSLSessionImpl() {
        this("NONE", "SSL_NULL_WITH_NULL_NULL", null, -1);
        valid = false;
    }

    SSLSessionImpl(String protocol, String suite, String host, int port) {
        this.protocol = protocol;
        this.suite = suite;
        this.host = host;
        this.port = port;
        valid = true;
        new java.security.SecureRandom().nextBytes(id);
    }

    public byte[] getId() {
        return id.clone();
    }

    public long getCreationTime() {
        return created;
    }

    public long getLastAccessedTime() {
        return created;
    }

    public synchronized void invalidate() {
        valid = false;
    }

    public synchronized boolean isValid() {
        return valid;
    }

    public synchronized void putValue(String name, Object value) {
        if (name == null || value == null) throw new IllegalArgumentException("arguments can not be null");
        values.put(name, value);
    }

    public synchronized Object getValue(String name) {
        if (name == null) throw new IllegalArgumentException("argument can not be null");
        return values.get(name);
    }

    public synchronized void removeValue(String name) {
        if (name == null) throw new IllegalArgumentException("argument can not be null");
        values.remove(name);
    }

    public synchronized String[] getValueNames() {
        String[] names = new String[values.size()];
        int count = 0;
        for (String name : values.keySet()) names[count++] = name;
        return names;
    }

    public String getCipherSuite() {
        return suite;
    }

    public String getProtocol() {
        return protocol;
    }

    public String getPeerHost() {
        return host;
    }

    public int getPeerPort() {
        return port;
    }

    public int getPacketBufferSize() {
        return 16709;
    }

    public int getApplicationBufferSize() {
        return 16704;
    }

    public String toString() {
        return "Session(" + created + "|" + suite + ")";
    }
}
