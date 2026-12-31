package javax.net.ssl;

import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.UnrecoverableKeyException;
import sun.security.ssl.Identity;

public class KeyManagerFactory {
    private final String algorithm;
    private KeyManager manager;

    private KeyManagerFactory(String algorithm) {
        this.algorithm = algorithm;
    }

    public static final String getDefaultAlgorithm() {
        return "SunX509";
    }

    public static final KeyManagerFactory getInstance(String algorithm) throws NoSuchAlgorithmException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        return switch (algorithm.toUpperCase(java.util.Locale.ENGLISH)) {
            case "SUNX509", "NEWSUNX509", "PKIX" -> new KeyManagerFactory(algorithm);
            default -> throw new NoSuchAlgorithmException(algorithm + " KeyManagerFactory not available");
        };
    }

    public final String getAlgorithm() {
        return algorithm;
    }

    /** Without a key store there are no keys. */
    public final void init(KeyStore ks, char[] password) throws KeyStoreException, NoSuchAlgorithmException, UnrecoverableKeyException {
        manager = Identity.manager(ks, password, algorithm.equalsIgnoreCase("SunX509"));
    }

    public final KeyManager[] getKeyManagers() {
        if (manager == null) throw new IllegalStateException("KeyManagerFactoryImpl is not initialized");
        return new KeyManager[] {manager};
    }
}
