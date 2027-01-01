package javax.net.ssl;

import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import sun.net.www.Handlers;
import sun.security.ssl.SSLSocketFactoryImpl;
import sun.security.ssl.Trust;

public class SSLContext {
    private static SSLContext one;

    private final String protocol;
    /** Null before `init`. */
    private Trust trust;

    private SSLContext(String protocol) {
        this.protocol = protocol;
    }

    public static synchronized SSLContext getDefault() throws NoSuchAlgorithmException {
        if (one == null) {
            one = new SSLContext("Default");
            one.trust = new Trust();
        }
        return one;
    }

    public static synchronized void setDefault(SSLContext context) {
        if (context == null) throw new NullPointerException();
        one = context;
    }

    public static SSLContext getInstance(String protocol) throws NoSuchAlgorithmException {
        if (protocol == null) throw new NullPointerException("null protocol name");
        return switch (protocol.toUpperCase(java.util.Locale.ROOT)) {
            case "DEFAULT" -> {
                SSLContext context = new SSLContext(protocol);
                context.trust = new Trust();
                yield context;
            }
            case "TLS", "SSL", "TLSV1", "SSLV3", "TLSV1.1", "TLSV1.2", "TLSV1.3" -> new SSLContext(protocol);
            default -> throw new NoSuchAlgorithmException(protocol + " SSLContext not available");
        };
    }

    public final String getProtocol() {
        return protocol;
    }

    private static X509TrustManager first(TrustManager[] managers) {
        for (TrustManager one : managers) if (one instanceof X509TrustManager manager) return manager;
        return new NoTrustManager();
    }

    /** Without a manager, the system or the trust store decides about certificates. */
    public final void init(KeyManager[] km, TrustManager[] tm, SecureRandom random) throws KeyManagementException {
        if (protocol.equalsIgnoreCase("Default")) throw new KeyManagementException("Default SSLContext is initialized automatically");
        if (km != null && km.length > 0) Handlers.stop("a KeyManager");
        trust = tm == null ? new Trust() : new Trust(first(tm));
    }

    public final SSLSocketFactory getSocketFactory() {
        if (trust == null) throw new IllegalStateException("SSLContext is not initialized");
        return new SSLSocketFactoryImpl(trust);
    }

    /** What a new socket has. */
    public final SSLParameters getDefaultSSLParameters() {
        return new SSLParameters(getSocketFactory().getDefaultCipherSuites(), new String[] {"TLSv1.3", "TLSv1.2"});
    }

    public final SSLParameters getSupportedSSLParameters() {
        return new SSLParameters(getSocketFactory().getSupportedCipherSuites(), new String[] {"TLSv1.3", "TLSv1.2", "TLSv1.1", "TLSv1", "SSLv3", "SSLv2Hello"});
    }
}
