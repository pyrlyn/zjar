package sun.security.ssl;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.KeyManagementException;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.UnrecoverableKeyException;
import java.security.cert.CertificateEncodingException;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECKey;
import java.util.Arrays;
import java.util.Locale;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLException;
import javax.net.ssl.X509KeyManager;
import javax.security.auth.x500.X500Principal;
import sun.security.util.Der;

/** Who a client is for a server that asks: a key and the certificates for it. */
public final class Identity {
    final X509Certificate[] chain;
    private final PrivateKey key;

    private Identity(PrivateKey key, X509Certificate[] chain) {
        this.key = key;
        this.chain = chain;
    }

    /** For a factory. */
    public static KeyManager manager(KeyStore store, char[] password, boolean isSimple) throws KeyStoreException, NoSuchAlgorithmException, UnrecoverableKeyException {
        if (isSimple) return new SunX509KeyManagerImpl(store, password);
        try {
            if (store != null) store.size();
        } catch (KeyStoreException e) {
            throw new KeyStoreException("initialization failed", new IllegalArgumentException("KeyStore not initialized"));
        }
        return new X509KeyManagerImpl(store, password);
    }

    /** The first one that counts, or null. */
    public static X509KeyManager first(KeyManager[] managers) {
        if (managers != null) for (KeyManager one : managers) if (one instanceof X509KeyManager manager) return manager;
        return null;
    }

    /** What the properties `javax.net.ssl.keyStore` and so on give the context for everybody. */
    public static X509KeyManager ofProperties() throws KeyManagementException {
        String name = System.getProperty("javax.net.ssl.keyStore", "");
        String type = System.getProperty("javax.net.ssl.keyStoreType", KeyStore.getDefaultType());
        String provider = System.getProperty("javax.net.ssl.keyStoreProvider", "");
        String word = System.getProperty("javax.net.ssl.keyStorePassword", "");
        char[] password = word.isEmpty() ? null : word.toCharArray();
        try {
            if (!provider.isEmpty() && !provider.equals("SunJSSE")) {
                throw Der.stop("the provider " + provider + " for the key store");
            }
            KeyStore store = type.isEmpty() ? null : KeyStore.getInstance(type);
            if (store != null) {
                if (name.isEmpty() || name.equals("NONE")) {
                    store.load(null, password);
                } else {
                    // As in Java, this one has no message.
                    if (!new File(name).exists()) throw new FileNotFoundException();
                    try (InputStream in = new FileInputStream(name)) {
                        store.load(in, password);
                    }
                }
            }
            return new SunX509KeyManagerImpl(store, password);
        } catch (IOException | GeneralSecurityException e) {
            throw new KeyManagementException(e.getMessage());
        }
    }

    /** Null if there are none that TLS can use. */
    static X509Certificate[] chain(Certificate[] all) {
        if (all == null || all.length == 0 || !(all[0] instanceof X509Certificate)) return null;
        X509Certificate[] chain = new X509Certificate[all.length];
        for (int i = 0; i < all.length; i++) chain[i] = (X509Certificate) all[i];
        return chain;
    }

    /** Whether the key is of that type, which can also name the type of the key that signed its certificate. */
    static boolean isOf(String type, X509Certificate[] chain) {
        if (type == null) return false;
        int at = type.indexOf('_');
        if (at < 0) return chain[0].getPublicKey().getAlgorithm().equals(type);
        if (!chain[0].getPublicKey().getAlgorithm().equals(type.substring(0, at))) return false;
        String signer = type.substring(at + 1);
        if (chain.length > 1) return chain[1].getPublicKey().getAlgorithm().equals(signer);
        return chain[0].getSigAlgName().toUpperCase(Locale.ENGLISH).contains("WITH" + signer.toUpperCase(Locale.ENGLISH));
    }

    /** Whether one of these made one of the certificates. None at all stand for everybody. */
    static boolean isFrom(Principal[] issuers, X509Certificate[] chain) {
        if (issuers == null || issuers.length == 0) return true;
        for (X509Certificate one : chain) for (Principal issuer : issuers) if (issuer instanceof X500Principal && issuer.equals(one.getIssuerX500Principal())) return true;
        return false;
    }

    /** Asks the manager in the order of Java. Null for a client that says nothing about itself. */
    static Identity choose(X509KeyManager manager, Request request, SSLSocketImpl socket) throws SSLException {
        try {
            String name = manager.chooseClientAlias(request.keyTypes(), request.issuers(), socket);
            if (name == null || name.isEmpty()) return null;
            PrivateKey key = manager.getPrivateKey(name);
            if (key == null) return null;
            X509Certificate[] chain = manager.getCertificateChain(name);
            if (chain == null || chain.length == 0) return null;
            // As in Java, what the server cannot use is as good as nothing.
            if (!key.getAlgorithm().equals(chain[0].getPublicKey().getAlgorithm()) || !request.isFor(key.getAlgorithm())) return null;
            request.check(chain[0].getPublicKey());
            return new Identity(key, chain.clone());
        } catch (RuntimeException e) {
            throw new SSLException("(internal_error) " + e.getMessage(), e);
        }
    }

    /** Gives it to the system for a connection. */
    void use(long tls) throws SSLException {
        byte[][] all = new byte[chain.length][];
        try {
            for (int i = 0; i < all.length; i++) {
                if (chain[i] == null) throw new NullPointerException("Cannot invoke \"java.security.cert.X509Certificate.getEncoded()\" because \"cert\" is null");
                all[i] = chain[i].getEncoded();
            }
        } catch (CertificateEncodingException | NullPointerException e) {
            throw new SSLException("(internal_error) " + e.getMessage(), e);
        }
        boolean isRsa = key.getAlgorithm().equals("RSA");
        int code = TlsCalls.identify(tls, Der.encode(Der.SEQUENCE, all), secret(isRsa), isRsa);
        if (code != 0) throw new SSLException("(internal_error) macOS cannot use the private key with its certificate");
    }

    /** The key as the system wants it. */
    private byte[] secret(boolean isRsa) throws SSLException {
        byte[] encoded = key.getEncoded();
        if (encoded == null || !"PKCS#8".equals(key.getFormat())) throw Der.stop("a private key without its encoding");
        try {
            Der in = new Der(encoded);
            in.next();
            in.next();
            byte[] own = in.next(Der.BYTES).content();
            if (isRsa) return own;
            Der inner = new Der(own);
            inner.next();
            byte[] number = inner.next(Der.BYTES).content();
            // The public point, and then the number with as many bytes as a part of it.
            byte[] point = point();
            int size = (point.length - 1) / 2;
            byte[] secret = Arrays.copyOf(point, point.length + size);
            int skip = Math.max(0, number.length - size);
            for (int i = 0; i < skip; i++) if (number[i] != 0) throw new IOException("too large");
            System.arraycopy(number, skip, secret, secret.length - (number.length - skip), number.length - skip);
            return secret;
        } catch (IOException e) {
            throw new SSLException("(internal_error) " + e.getMessage(), e);
        }
    }

    private byte[] point() throws IOException {
        // An algorithm and the bits.
        Der in = new Der(chain[0].getPublicKey().getEncoded());
        in.next();
        return in.next().bitBytes(3);
    }

    static int size(ECKey key) {
        return key.getParams().getOrder().bitLength();
    }
}
