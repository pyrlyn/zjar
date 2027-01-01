package javax.net.ssl;

/** Only the type, for an X509ExtendedTrustManager. zjar makes none. */
public abstract class SSLEngine {
    private final String host;
    private final int port;

    protected SSLEngine() {
        this(null, -1);
    }

    protected SSLEngine(String peerHost, int peerPort) {
        host = peerHost;
        port = peerPort;
    }

    public String getPeerHost() {
        return host;
    }

    public int getPeerPort() {
        return port;
    }
}
