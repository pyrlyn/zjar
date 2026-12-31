package javax.net.ssl;

import java.security.KeyManagementException;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import sun.security.ssl.Identity;
import sun.security.ssl.SSLSocketFactoryImpl;
import sun.security.ssl.Trust;

public class SSLContext {
    private static SSLContext one;
    /** Why there is no context for everybody. As in Java, it does not try again. */
    private static NoSuchAlgorithmException problem;

    private final String protocol;
    /** Null before `init`. */
    private Trust trust;

    private SSLContext(String protocol) {
        this.protocol = protocol;
    }

    public static synchronized SSLContext getDefault() throws NoSuchAlgorithmException {
        if (one == null) one = ready("Default");
        return one;
    }

    private static synchronized SSLContext ready(String protocol) throws NoSuchAlgorithmException {
        SSLContext context = new SSLContext(protocol);
        try {
            if (problem == null) {
                // As in Java, a broken trust store is found before a broken key store.
                X509TrustManager all = Trust.manager(null, false);
                context.trust = new Trust(all, Identity.ofProperties());
            }
        } catch (KeyManagementException | KeyStoreException e) {
            problem = new NoSuchAlgorithmException("Error constructing implementation (algorithm: Default, provider: SunJSSE, class: sun.security.ssl.SSLContextImpl$DefaultSSLContext)", new KeyManagementException(e.getMessage()));
        }
        if (problem != null) throw problem;
        return context;
    }

    public static synchronized void setDefault(SSLContext context) {
        if (context == null) throw new NullPointerException();
        one = context;
    }

    public static SSLContext getInstance(String protocol) throws NoSuchAlgorithmException {
        if (protocol == null) throw new NullPointerException("null protocol name");
        return switch (protocol.toUpperCase(java.util.Locale.ROOT)) {
            case "DEFAULT" -> ready(protocol);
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
        try {
            trust = tm == null ? new Trust(Identity.first(km)) : new Trust(first(tm), Identity.first(km));
        } catch (KeyStoreException e) {
            // As in Java, the connections find out.
            trust = new Trust(new NoTrustManager(), Identity.first(km));
        }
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
