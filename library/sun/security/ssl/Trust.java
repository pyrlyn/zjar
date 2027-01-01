package sun.security.ssl;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.net.ssl.X509KeyManager;
import javax.net.ssl.X509TrustManager;
import sun.security.util.Der;

/** Who decides about the certificates of servers in a context: the program, the file that `javax.net.ssl.trustStore` names, or the system. And who has those of the client. */
public final class Trust {
    private final X509TrustManager manager;
    /** Null if the client has none. */
    final X509KeyManager keys;

    /** For a context without a manager of its own. */
    public Trust(X509KeyManager keys) throws KeyStoreException {
        this(manager(null, false), keys);
    }

    public Trust(X509TrustManager manager, X509KeyManager keys) {
        this.keys = keys;
        this.manager = manager instanceof X509TrustManagerImpl own && own.isOfSystem() ? null : manager;
    }

    /** Null if the system decides. */
    X509TrustManager manager() {
        return manager;
    }

    /** For a factory. Without a key store it is the one of a context without a manager. */
    public static X509TrustManager manager(KeyStore store, boolean isSimple) throws KeyStoreException {
        if (store == null) {
            try {
                return new X509TrustManagerImpl(fromFile(), isSimple);
            } catch (IOException | GeneralSecurityException e) {
                throw new KeyStoreException("problem accessing trust store", e);
            }
        }
        List<X509Certificate> trusted;
        try {
            trusted = trusted(store);
        } catch (KeyStoreException e) {
            // As in Java, a store that nobody loaded has none.
            trusted = List.of();
        }
        return new X509TrustManagerImpl(trusted, isSimple);
    }

    /** Null if no property names a file that is there. As in Java, a wrong name is as good as none. */
    private static List<X509Certificate> fromFile() throws IOException, GeneralSecurityException {
        String name = System.getProperty("javax.net.ssl.trustStore");
        if ("NONE".equals(name)) return List.of();
        String password = System.getProperty("javax.net.ssl.trustStorePassword", "");
        String provider = System.getProperty("javax.net.ssl.trustStoreProvider", "");
        if (!provider.isEmpty() && !provider.equals("SunJSSE")) throw Der.stop("the provider " + provider + " for the trust store");
        KeyStore store = KeyStore.getInstance(System.getProperty("javax.net.ssl.trustStoreType", KeyStore.getDefaultType()));
        if (name == null || !new File(name).isFile() || !new File(name).canRead()) return null;
        try (InputStream in = new FileInputStream(name)) {
            store.load(in, password.isEmpty() ? null : password.toCharArray());
        }
        return trusted(store);
    }

    /** As in Java, the own certificate of a key is trusted too, but not whoever it comes from. */
    private static List<X509Certificate> trusted(KeyStore store) throws KeyStoreException {
        List<X509Certificate> trusted = new ArrayList<>();
        for (String name : Collections.list(store.aliases())) {
            Certificate one = store.getCertificate(name);
            if (one instanceof X509Certificate certificate) trusted.add(certificate);
        }
        return trusted;
    }
}
