package java.security;

import java.io.IOException;
import java.io.InputStream;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.Hashtable;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import sun.security.pkcs12.KeyEntries;
import sun.security.pkcs12.KeyEntries.Entry;
import sun.security.util.Der;

/** Certificates that the owner trusts, and keys. Nobody can get the keys. */
public class KeyStore {
    private final String type;
    private final boolean isOld;
    /** Null before `load`. */
    private Map<String, Entry> entries;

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

    private Map<String, Entry> entries() throws KeyStoreException {
        if (entries == null) throw new KeyStoreException("Uninitialized keystore");
        return entries;
    }

    private Entry entry(String alias) throws KeyStoreException {
        return entries().get(alias.toLowerCase(Locale.ENGLISH));
    }

    /** Without a stream, the key store is empty. */
    public final void load(InputStream stream, char[] password) throws IOException, NoSuchAlgorithmException, CertificateException {
        if (stream != null) entries = KeyEntries.read(stream.readAllBytes(), isOld, password);
        else entries = isOld ? new Hashtable<>() : new LinkedHashMap<>();
    }

    public final Key getKey(String alias, char[] password) throws KeyStoreException, NoSuchAlgorithmException, UnrecoverableKeyException {
        Entry entry = entry(alias);
        if (entry == null || !entry.isKey) return null;
        throw Der.stop("a private key of a key store");
    }

    public final Certificate[] getCertificateChain(String alias) throws KeyStoreException {
        Entry entry = entry(alias);
        return entry == null || !entry.isKey || entry.chain == null ? null : entry.chain.clone();
    }

    public final Certificate getCertificate(String alias) throws KeyStoreException {
        Entry entry = entry(alias);
        return entry == null || entry.chain == null || entry.chain.length == 0 ? null : entry.chain[0];
    }

    public final Date getCreationDate(String alias) throws KeyStoreException {
        Entry entry = entry(alias);
        return entry == null ? null : new Date(entry.date.getTime());
    }

    public final void setCertificateEntry(String alias, Certificate cert) throws KeyStoreException {
        Entry entry = entry(alias);
        if (entry != null && entry.isKey) throw new KeyStoreException("Cannot overwrite own certificate");
        entries.put(alias.toLowerCase(Locale.ENGLISH), new Entry(false, new Certificate[] {cert}, new Date()));
    }

    public final void deleteEntry(String alias) throws KeyStoreException {
        entries().remove(alias.toLowerCase(Locale.ENGLISH));
    }

    public final Enumeration<String> aliases() throws KeyStoreException {
        return entries() instanceof Hashtable<String, Entry> table ? table.keys() : Collections.enumeration(entries.keySet());
    }

    public final boolean containsAlias(String alias) throws KeyStoreException {
        return entry(alias) != null;
    }

    public final int size() throws KeyStoreException {
        return entries().size();
    }

    public final boolean isKeyEntry(String alias) throws KeyStoreException {
        Entry entry = entry(alias);
        return entry != null && entry.isKey;
    }

    public final boolean isCertificateEntry(String alias) throws KeyStoreException {
        Entry entry = entry(alias);
        return entry != null && !entry.isKey;
    }

    public final String getCertificateAlias(Certificate cert) throws KeyStoreException {
        for (Map.Entry<String, Entry> one : entries().entrySet()) {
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
