package java.security;

import java.io.IOException;
import java.io.InputStream;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.Hashtable;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.security.auth.Destroyable;
import javax.security.auth.x500.X500Principal;
import sun.security.pkcs12.HiddenKey;
import sun.security.pkcs12.KeyEntries;
import sun.security.util.Der;

/** Certificates that the owner trusts, and private keys. */
public class KeyStore {
    private final String type;
    private boolean isOld;
    /** Null before `load`. */
    private Map<String, KeyEntries.Entry> entries;

    public interface Entry {
        default Set<Attribute> getAttributes() {
            return Collections.emptySet();
        }

        interface Attribute {
            String getName();

            String getValue();
        }
    }

    public interface ProtectionParameter {}

    public static class PasswordProtection implements ProtectionParameter, Destroyable {
        private final char[] password;
        private volatile boolean destroyed;

        public PasswordProtection(char[] password) {
            this.password = password == null ? null : password.clone();
        }

        public synchronized char[] getPassword() {
            if (destroyed) throw new IllegalStateException("password has been cleared");
            return password;
        }

        @Override
        public synchronized void destroy() {
            destroyed = true;
            if (password != null) for (int i = 0; i < password.length; i++) password[i] = ' ';
        }

        @Override
        public synchronized boolean isDestroyed() {
            return destroyed;
        }
    }

    public static final class PrivateKeyEntry implements Entry {
        private final PrivateKey key;
        private final Certificate[] chain;
        private final boolean hasAttributes;

        public PrivateKeyEntry(PrivateKey privateKey, Certificate[] chain) {
            this(privateKey, chain, false);
        }

        private PrivateKeyEntry(PrivateKey privateKey, Certificate[] chain, boolean hasAttributes) {
            this.hasAttributes = hasAttributes;
            if (privateKey == null || chain == null) throw new NullPointerException("invalid null input");
            if (chain.length == 0) throw new IllegalArgumentException("invalid zero-length input chain");
            Certificate[] own = chain.clone();
            for (int i = 0; i < own.length; i++) {
                if (own[i] == null) throw new NullPointerException("Cannot invoke \"java.security.cert.Certificate.getType()\" because \"clonedChain[" + (i == 0 ? "0" : "i") + "]\" is null");
                if (!own[i].getType().equals(own[0].getType())) throw new IllegalArgumentException("chain does not contain certificates of the same type");
            }
            if (!privateKey.getAlgorithm().equals(own[0].getPublicKey().getAlgorithm())) throw new IllegalArgumentException("private key algorithm does not match algorithm of public key in end entity certificate (at index 0)");
            key = privateKey;
            if (own[0] instanceof X509Certificate && !(own instanceof X509Certificate[])) {
                Certificate[] all = new X509Certificate[own.length];
                System.arraycopy(own, 0, all, 0, own.length);
                own = all;
            }
            this.chain = own;
        }

        public PrivateKey getPrivateKey() {
            return key;
        }

        public Certificate[] getCertificateChain() {
            return chain.clone();
        }

        public Certificate getCertificate() {
            return chain[0];
        }

        @Override
        public Set<Attribute> getAttributes() {
            if (hasAttributes) throw Der.stop("the attributes of an entry of a key store of the type PKCS12");
            return Collections.emptySet();
        }

        @Override
        public String toString() {
            StringBuilder text = new StringBuilder("Private key entry and certificate chain with " + chain.length + " elements:\n");
            for (Certificate one : chain) text.append(one).append('\n');
            return text.toString();
        }
    }

    public static final class TrustedCertificateEntry implements Entry {
        private final Certificate cert;
        private final boolean hasAttributes;

        public TrustedCertificateEntry(Certificate trustedCert) {
            this(trustedCert, false);
        }

        private TrustedCertificateEntry(Certificate trustedCert, boolean hasAttributes) {
            this.hasAttributes = hasAttributes;
            if (trustedCert == null) throw new NullPointerException("invalid null input");
            cert = trustedCert;
        }

        public Certificate getTrustedCertificate() {
            return cert;
        }

        @Override
        public Set<Attribute> getAttributes() {
            if (hasAttributes) throw Der.stop("the attributes of an entry of a key store of the type PKCS12");
            return Collections.emptySet();
        }

        @Override
        public String toString() {
            return "Trusted certificate entry:\n" + cert;
        }
    }

    private KeyStore(String type, boolean isOld) {
        this.type = type;
        this.isOld = isOld;
    }

    public static KeyStore getInstance(String type) throws KeyStoreException {
        if (type == null) throw new NullPointerException("null type name");
        return switch (type.toUpperCase(Locale.ENGLISH)) {
            case "JKS" -> new KeyStore(type, true);
            case "PKCS12" -> new KeyStore(type, false);
            case "JCEKS", "DKS", "CASEEXACTJKS", "KEYCHAINSTORE" -> throw Der.stop("a key store of the type " + type);
            default -> throw new KeyStoreException(type + " not found", new NoSuchAlgorithmException(type + " KeyStore not available"));
        };
    }

    public static final String getDefaultType() {
        return "pkcs12";
    }

    public final String getType() {
        return type;
    }

    private Map<String, KeyEntries.Entry> entries() throws KeyStoreException {
        if (entries == null) throw new KeyStoreException("Uninitialized keystore");
        return entries;
    }

    private KeyEntries.Entry entry(String alias) throws KeyStoreException {
        return entries().get(alias.toLowerCase(Locale.ENGLISH));
    }

    /** Without a stream, the key store is empty. */
    public final void load(InputStream stream, char[] password) throws IOException, NoSuchAlgorithmException, CertificateException {
        if (stream != null) entries = KeyEntries.read(stream.readAllBytes(), isOld, password);
        else entries = isOld ? new Hashtable<>() : new LinkedHashMap<>();
        // A file can be of the other type.
        isOld = entries instanceof Hashtable;
    }

    public final Key getKey(String alias, char[] password) throws KeyStoreException, NoSuchAlgorithmException, UnrecoverableKeyException {
        KeyEntries.Entry entry = entry(alias);
        if (entry == null || !entry.isKey) return null;
        if (entry.key == null) throw Der.stop("a secret key of a key store");
        return entry.key.get(password);
    }

    public final Certificate[] getCertificateChain(String alias) throws KeyStoreException {
        KeyEntries.Entry entry = entry(alias);
        return entry == null || !entry.isKey || entry.chain == null ? null : entry.chain.clone();
    }

    public final Certificate getCertificate(String alias) throws KeyStoreException {
        KeyEntries.Entry entry = entry(alias);
        return entry == null || entry.chain == null || entry.chain.length == 0 ? null : entry.chain[0];
    }

    public final Date getCreationDate(String alias) throws KeyStoreException {
        KeyEntries.Entry entry = entry(alias);
        return entry == null ? null : new Date(entry.date.getTime());
    }

    public final void setCertificateEntry(String alias, Certificate cert) throws KeyStoreException {
        KeyEntries.Entry entry = entry(alias);
        if (entry != null && entry.isKey) throw new KeyStoreException("Cannot overwrite own certificate");
        entries.put(alias.toLowerCase(Locale.ENGLISH), new KeyEntries.Entry(cert));
    }

    public final void setKeyEntry(String alias, Key key, char[] password, Certificate[] chain) throws KeyStoreException {
        entries();
        if (key instanceof PrivateKey && (chain == null || chain.length == 0)) throw new IllegalArgumentException("Private key must be accompanied by certificate chain");
        if (isOld) {
            HiddenKey hidden = HiddenKey.old(key, password);
            entries.put(alias.toLowerCase(Locale.ENGLISH), new KeyEntries.Entry(hidden, chain.clone()));
            return;
        }
        try {
            HiddenKey hidden = HiddenKey.of(key, password);
            for (Certificate one : chain) if (one == null) throw new NullPointerException("Cannot invoke \"Object.getClass()\" because \"cert\" is null");
            if (chain.length > 1 && !isChain(chain)) throw new KeyStoreException("Certificate chain is not valid");
            entries.put(alias.toLowerCase(Locale.ENGLISH), new KeyEntries.Entry(hidden, chain.clone()));
        } catch (UnrecoverableKeyException | NullPointerException e) {
            throw new KeyStoreException("Key protection algorithm not found: " + e, e);
        }
    }

    /** Whether each one comes from the one after it, and none is there twice. */
    private static boolean isChain(Certificate[] chain) {
        for (int i = 0; i < chain.length; i++) {
            if (!(chain[i] instanceof X509Certificate one)) return false;
            for (int j = 0; j < i; j++) if (one.equals(chain[j])) return false;
            if (i + 1 == chain.length) return true;
            X500Principal issuer = one.getIssuerX500Principal();
            if (!(chain[i + 1] instanceof X509Certificate next) || !issuer.equals(next.getSubjectX500Principal())) return false;
        }
        return true;
    }

    public final Entry getEntry(String alias, ProtectionParameter protParam) throws NoSuchAlgorithmException, UnrecoverableEntryException, KeyStoreException {
        if (alias == null) throw new NullPointerException("invalid null input");
        KeyEntries.Entry entry = entry(alias);
        if (entry == null) return null;
        if (protParam == null) {
            if (entry.isKey) throw new UnrecoverableKeyException("requested entry requires a password");
            return new TrustedCertificateEntry(entry.chain[0], !isOld);
        }
        if (!(protParam instanceof PasswordProtection protection)) throw new UnsupportedOperationException();
        if (!entry.isKey) throw new UnsupportedOperationException("trusted certificate entries are not password-protected");
        return new PrivateKeyEntry((PrivateKey) getKey(alias, protection.getPassword()), getCertificateChain(alias), !isOld);
    }

    public final void setEntry(String alias, Entry entry, ProtectionParameter protParam) throws KeyStoreException {
        if (alias == null || entry == null) throw new NullPointerException("invalid null input");
        entries();
        if (protParam != null && !(protParam instanceof PasswordProtection)) throw new KeyStoreException("unsupported protection parameter");
        char[] password = protParam instanceof PasswordProtection protection ? protection.getPassword() : null;
        if (entry instanceof TrustedCertificateEntry trusted) {
            if (password != null) throw new KeyStoreException("trusted certificate entries are not password-protected");
            setCertificateEntry(alias, trusted.getTrustedCertificate());
        } else if (entry instanceof PrivateKeyEntry own) {
            if (password == null) throw new KeyStoreException("non-null password required to create PrivateKeyEntry");
            setKeyEntry(alias, own.getPrivateKey(), password, own.getCertificateChain());
        } else {
            throw new KeyStoreException("unsupported entry type: " + entry.getClass().getName());
        }
    }

    public final boolean entryInstanceOf(String alias, Class<? extends Entry> entryClass) throws KeyStoreException {
        if (alias == null || entryClass == null) throw new NullPointerException("invalid null input");
        KeyEntries.Entry entry = entry(alias);
        return entry != null && entryClass == (entry.isKey ? PrivateKeyEntry.class : TrustedCertificateEntry.class);
    }

    public final void deleteEntry(String alias) throws KeyStoreException {
        entries().remove(alias.toLowerCase(Locale.ENGLISH));
    }

    public final Enumeration<String> aliases() throws KeyStoreException {
        return entries() instanceof Hashtable<String, KeyEntries.Entry> table ? table.keys() : Collections.enumeration(entries.keySet());
    }

    public final boolean containsAlias(String alias) throws KeyStoreException {
        return entry(alias) != null;
    }

    public final int size() throws KeyStoreException {
        return entries().size();
    }

    public final boolean isKeyEntry(String alias) throws KeyStoreException {
        KeyEntries.Entry entry = entry(alias);
        return entry != null && entry.isKey;
    }

    public final boolean isCertificateEntry(String alias) throws KeyStoreException {
        KeyEntries.Entry entry = entry(alias);
        return entry != null && !entry.isKey;
    }

    public final String getCertificateAlias(Certificate cert) throws KeyStoreException {
        for (Map.Entry<String, KeyEntries.Entry> one : entries().entrySet()) {
            Certificate[] chain = one.getValue().chain;
            if (chain != null && chain.length > 0 && chain[0] == null) {
                // Only one of the type JKS has a hash table.
                if (entries instanceof Hashtable) throw new NullPointerException("Cannot invoke \"java.security.cert.Certificate.equals(Object)\" because \"certElem\" is null");
                continue;
            }
            if (chain != null && chain.length > 0 && chain[0].equals(cert)) return one.getKey();
        }
        return null;
    }
}
