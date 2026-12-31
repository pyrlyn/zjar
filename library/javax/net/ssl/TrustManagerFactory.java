package javax.net.ssl;

import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import sun.security.ssl.Trust;

public class TrustManagerFactory {
    private final String algorithm;
    private TrustManager manager;

    private TrustManagerFactory(String algorithm) {
        this.algorithm = algorithm;
    }

    public static final String getDefaultAlgorithm() {
        return "PKIX";
    }

    public static final TrustManagerFactory getInstance(String algorithm) throws NoSuchAlgorithmException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        return switch (algorithm.toUpperCase(java.util.Locale.ENGLISH)) {
            case "PKIX", "SUNPKIX", "X509", "X.509", "SUNX509" -> new TrustManagerFactory(algorithm);
            default -> throw new NoSuchAlgorithmException(algorithm + " TrustManagerFactory not available");
        };
    }

    public final String getAlgorithm() {
        return algorithm;
    }

    /** Without a key store, what connections trust that have no manager. */
    public final void init(KeyStore ks) throws KeyStoreException {
        manager = Trust.manager(ks, algorithm.equalsIgnoreCase("SunX509"));
    }

    public final TrustManager[] getTrustManagers() {
        if (manager == null) throw new IllegalStateException("TrustManagerFactoryImpl is not initialized");
        return new TrustManager[] {manager};
    }
}
