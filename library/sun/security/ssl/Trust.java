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
import javax.net.ssl.X509TrustManager;

/** Who decides about the certificates of servers in a context: the program, the file that `javax.net.ssl.trustStore` names, or the system. */
public final class Trust {
    private X509TrustManager manager;
    private boolean read;
    private IOException problem;

    public Trust() {}

    public Trust(X509TrustManager manager) {
        this.manager = manager instanceof X509TrustManagerImpl own && own.isOfSystem() ? null : manager;
        read = true;
    }

    /** Null if the system decides. Looks for the file when the first connection needs it. */
    synchronized X509TrustManager manager() throws IOException {
        if (!read) {
            read = true;
            try {
                List<X509Certificate> trusted = fromFile();
                if (trusted != null) manager = new X509TrustManagerImpl(trusted, false);
            } catch (IOException e) {
                problem = e;
            } catch (GeneralSecurityException e) {
                problem = new IOException(e.getMessage(), e);
            }
        }
        if (problem != null) throw new IOException(problem.getMessage(), problem);
        return manager;
    }

    /** For a factory. Without a key store it is the one of `manager`. */
    public static X509TrustManager manager(KeyStore store, boolean isSimple) throws KeyStoreException {
        try {
            return new X509TrustManagerImpl(store == null ? fromFile() : trusted(store), isSimple);
        } catch (KeyStoreException e) {
            throw e;
        } catch (IOException | GeneralSecurityException e) {
            throw new KeyStoreException("problem accessing trust store", e);
        }
    }

    /** Null if there is no such property. */
    private static List<X509Certificate> fromFile() throws IOException, GeneralSecurityException {
        String name = System.getProperty("javax.net.ssl.trustStore");
        if (name == null) return null;
        if (name.equals("NONE") || !new File(name).isFile()) return List.of();
        String password = System.getProperty("javax.net.ssl.trustStorePassword", "");
        KeyStore store = KeyStore.getInstance(System.getProperty("javax.net.ssl.trustStoreType", KeyStore.getDefaultType()));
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
