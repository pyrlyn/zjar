package sun.security.ssl;

import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.cert.CertificateException;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateNotYetValidException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.X509ExtendedKeyManager;
import javax.net.ssl.X509KeyManager;
import sun.security.x509.Limits;

/** The one that prefers certificates which are valid now and for what they are needed. Its names of keys have a number that is never used again. */
final class X509KeyManagerImpl extends X509ExtendedKeyManager implements X509KeyManager {
    /** What a certificate is good for, the best first. */
    private static final int GOOD = 0;
    private static final int WRONG_TIME = 1;
    private static final int WRONG_USE = 2;
    private static final int GRADES = 3;

    private static final String ANY = "2.5.29.37.0";
    private static final String SERVER = "1.3.6.1.5.5.7.3.1";
    private static final String CLIENT = "1.3.6.1.5.5.7.3.2";

    private final KeyStore store;
    private final KeyStore.PasswordProtection password;
    private final AtomicLong count = new AtomicLong();

    /** Without a store there are no keys. */
    X509KeyManagerImpl(KeyStore store, char[] password) {
        this.store = store;
        this.password = new KeyStore.PasswordProtection(password);
    }

    /** Null if there is no such key, or not with this password. */
    private KeyStore.PrivateKeyEntry entry(String alias) {
        if (alias == null || store == null) return null;
        int first = alias.indexOf('.');
        int second = alias.indexOf('.', first + 1);
        if (first < 0 || second < 0 || !alias.substring(first + 1, second).equals("0")) return null;
        try {
            return store.getEntry(alias.substring(second + 1), password) instanceof KeyStore.PrivateKeyEntry entry ? entry : null;
        } catch (GeneralSecurityException | UnsupportedOperationException e) {
            return null;
        }
    }

    /** A key that a certificate is there for. */
    private static final class Found {
        final String name;
        final X509Certificate[] chain;
        /** Of the certificate. */
        final int grade;
        /** Which of the types it is. */
        final int type;

        Found(String name, X509Certificate[] chain, int grade, int type) {
            this.name = name;
            this.chain = chain;
            this.grade = grade;
            this.type = type;
        }

        boolean isBetterThan(Found other) {
            return grade != other.grade ? grade < other.grade : type < other.type;
        }
    }

    /** In the order of the store. */
    private List<Found> find(String[] types, Principal[] issuers, boolean isServer) {
        List<Found> all = new ArrayList<>();
        if (types == null) return all;
        for (int i = 0; i < types.length; i++) {
            if (types[i] != null) continue;
            if (i == 0) return all;
            throw new NullPointerException("Cannot invoke \"String.indexOf(int)\" because \"algorithm\" is null");
        }
        if (store == null) return all;
        for (String name : aliases()) {
            X509Certificate[] chain = chain(name);
            if (chain == null || !Identity.isFrom(issuers, chain)) continue;
            int type = 0;
            while (type < types.length && !Identity.isOf(types[type], chain)) type++;
            if (type < types.length) all.add(new Found(name, chain, grade(chain[0], isServer), type));
        }
        return all;
    }

    private List<String> aliases() {
        try {
            return Collections.list(store.aliases());
        } catch (KeyStoreException e) {
            return List.of();
        }
    }

    private X509Certificate[] chain(String name) {
        try {
            return store.isKeyEntry(name) ? Identity.chain(store.getCertificateChain(name)) : null;
        } catch (KeyStoreException e) {
            return null;
        }
    }

    private static int grade(X509Certificate one, boolean isServer) {
        try {
            List<String> uses = one.getExtendedKeyUsage();
            if (uses != null && !uses.contains(ANY) && !uses.contains(isServer ? SERVER : CLIENT)) return WRONG_USE;
        } catch (CertificateException e) {
            return WRONG_USE;
        }
        // 0 is for signatures, 2 for keys to encrypt, and 4 for keys to agree on.
        boolean[] usage = one.getKeyUsage();
        if (usage != null) {
            boolean isRsa = one.getPublicKey().getAlgorithm().equals("RSA");
            if (!isServer ? !usage[0] : isRsa ? !usage[0] && !usage[2] : !usage[0] || !usage[4]) return WRONG_USE;
        }
        try {
            one.checkValidity();
            return GOOD;
        } catch (CertificateExpiredException | CertificateNotYetValidException e) {
            return WRONG_TIME;
        }
    }

    private static boolean isTaken(X509Certificate[] chain, List<String> algorithms) {
        for (X509Certificate one : chain) if (Limits.isWeak(one) || algorithms != null && !algorithms.contains(one.getSigAlgName())) return false;
        return true;
    }

    private String numbered(String name) {
        return count.incrementAndGet() + ".0." + name;
    }

    /** The best ones first. */
    private String[] all(String type, Principal[] issuers, boolean isServer) {
        List<Found> found = find(new String[] {type}, issuers, isServer);
        if (found.isEmpty()) return null;
        String[] all = new String[found.size()];
        int count = 0;
        for (int grade = 0; grade < GRADES; grade++) for (Found one : found) if (one.grade == grade) all[count++] = numbered(one.name);
        return all;
    }

    private String choose(String[] types, Principal[] issuers, boolean isServer, Socket socket) {
        List<String> algorithms = socket instanceof SSLSocketImpl own ? own.algorithms() : null;
        Found first = null, best = null;
        for (Found one : find(types, issuers, isServer)) {
            if (!isTaken(one.chain, algorithms)) continue;
            if (first == null) first = one;
            if (best == null || one.isBetterThan(best)) best = one;
        }
        if (best == null) return null;
        // As in Java, a good one that comes first is only worse than a good one of the first type.
        return numbered(first.grade == GOOD && best.type > 0 ? first.name : best.name);
    }

    @Override
    public String[] getClientAliases(String keyType, Principal[] issuers) {
        return all(keyType, issuers, false);
    }

    @Override
    public String[] getServerAliases(String keyType, Principal[] issuers) {
        return all(keyType, issuers, true);
    }

    @Override
    public String chooseClientAlias(String[] keyType, Principal[] issuers, Socket socket) {
        return choose(keyType, issuers, false, socket);
    }

    @Override
    public String chooseEngineClientAlias(String[] keyType, Principal[] issuers, SSLEngine engine) {
        return choose(keyType, issuers, false, null);
    }

    @Override
    public String chooseServerAlias(String keyType, Principal[] issuers, Socket socket) {
        return choose(new String[] {keyType}, issuers, true, socket);
    }

    @Override
    public String chooseEngineServerAlias(String keyType, Principal[] issuers, SSLEngine engine) {
        return choose(new String[] {keyType}, issuers, true, null);
    }

    @Override
    public X509Certificate[] getCertificateChain(String alias) {
        KeyStore.PrivateKeyEntry entry = entry(alias);
        return entry == null ? null : Identity.chain(entry.getCertificateChain());
    }

    @Override
    public PrivateKey getPrivateKey(String alias) {
        KeyStore.PrivateKeyEntry entry = entry(alias);
        return entry == null ? null : entry.getPrivateKey();
    }
}
