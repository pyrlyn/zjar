package sun.security.ssl;

import java.security.Principal;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSession;
import sun.security.x509.X509CertImpl;

final class SSLSessionImpl implements SSLSession {
    private static int made;

    private final long created = System.currentTimeMillis();
    private final byte[] id = new byte[32];
    private final String protocol;
    private final String suite;
    private final String host;
    private final int port;
    private final Map<String, Object> values = new HashMap<>();
    /** The certificates of the server, as it sent them. */
    private final List<byte[]> peers;
    /** What the client sent. Null if it did not. */
    private final X509Certificate[] own;
    private X509Certificate[] chain;
    private boolean valid;

    /** The one before there is a handshake, or after it failed. */
    SSLSessionImpl() {
        this("NONE", "SSL_NULL_WITH_NULL_NULL", null, -1, List.of(), null);
        valid = false;
    }

    SSLSessionImpl(String protocol, String suite, String host, int port, List<byte[]> peers, X509Certificate[] own) {
        this.protocol = protocol;
        this.suite = suite;
        this.host = host;
        this.port = port;
        this.peers = peers;
        this.own = own;
        valid = true;
        new java.security.SecureRandom().nextBytes(id);
    }

    static X509Certificate[] chain(List<byte[]> peers) throws SSLException {
        X509Certificate[] chain = new X509Certificate[peers.size()];
        try {
            for (int i = 0; i < chain.length; i++) chain[i] = new X509CertImpl(peers.get(i));
        } catch (CertificateException e) {
            throw Names.problem("bad_certificate", e);
        }
        return chain;
    }

    private synchronized X509Certificate[] chain() throws SSLPeerUnverifiedException {
        if (peers.isEmpty()) throw new SSLPeerUnverifiedException("peer not authenticated");
        try {
            if (chain == null) chain = chain(peers);
        } catch (SSLException e) {
            SSLPeerUnverifiedException problem = new SSLPeerUnverifiedException(e.getMessage());
            problem.initCause(e);
            throw problem;
        }
        return chain;
    }

    public Certificate[] getPeerCertificates() throws SSLPeerUnverifiedException {
        return Arrays.copyOf(chain(), peers.size());
    }

    public Certificate[] getLocalCertificates() {
        return own == null ? null : own.clone();
    }

    public Principal getPeerPrincipal() throws SSLPeerUnverifiedException {
        return chain()[0].getSubjectX500Principal();
    }

    public Principal getLocalPrincipal() {
        return own == null ? null : own[0].getSubjectX500Principal();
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
