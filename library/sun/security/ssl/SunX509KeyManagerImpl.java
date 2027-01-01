package sun.security.ssl;

import java.net.Socket;
import java.security.Key;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.UnrecoverableKeyException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.X509ExtendedKeyManager;

/** The simple one: it takes the first key of the right type, whatever its certificate is for. */
final class SunX509KeyManagerImpl extends X509ExtendedKeyManager {
    private static final class Own {
        final PrivateKey key;
        final X509Certificate[] chain;

        Own(PrivateKey key, X509Certificate[] chain) {
            this.key = key;
            this.chain = chain;
        }
    }

    /** In the order of such a map, as in Java. */
    private final Map<String, Own> keys = new HashMap<>();

    /** Without a store there are no keys. */
    SunX509KeyManagerImpl(KeyStore store, char[] password) throws KeyStoreException, NoSuchAlgorithmException, UnrecoverableKeyException {
        if (store == null) return;
        for (String name : Collections.list(store.aliases())) {
            if (!store.isKeyEntry(name)) continue;
            Key key = store.getKey(name, password);
            X509Certificate[] chain = Identity.chain(store.getCertificateChain(name));
            if (key instanceof PrivateKey own && chain != null) keys.put(name, new Own(own, chain));
        }
    }

    private List<String> names(String type, Principal[] issuers) {
        List<String> names = new ArrayList<>();
        for (Map.Entry<String, Own> one : keys.entrySet()) {
            Own own = one.getValue();
            if (Identity.isOf(type, own.chain) && Identity.isFrom(issuers, own.chain)) names.add(one.getKey());
        }
        return names;
    }

    @Override
    public String[] getClientAliases(String keyType, Principal[] issuers) {
        List<String> names = names(keyType, issuers);
        return names.isEmpty() ? null : names.toArray(new String[0]);
    }

    @Override
    public String[] getServerAliases(String keyType, Principal[] issuers) {
        return getClientAliases(keyType, issuers);
    }

    @Override
    public String chooseClientAlias(String[] keyType, Principal[] issuers, Socket socket) {
        if (keyType == null) return null;
        for (String type : keyType) {
            List<String> names = names(type, issuers);
            if (!names.isEmpty()) return names.get(0);
        }
        return null;
    }

    @Override
    public String chooseEngineClientAlias(String[] keyType, Principal[] issuers, SSLEngine engine) {
        return chooseClientAlias(keyType, issuers, null);
    }

    @Override
    public String chooseServerAlias(String keyType, Principal[] issuers, Socket socket) {
        return chooseClientAlias(new String[] {keyType}, issuers, socket);
    }

    @Override
    public String chooseEngineServerAlias(String keyType, Principal[] issuers, SSLEngine engine) {
        return chooseServerAlias(keyType, issuers, null);
    }

    @Override
    public X509Certificate[] getCertificateChain(String alias) {
        Own own = keys.get(alias);
        return own == null ? null : own.chain.clone();
    }

    @Override
    public PrivateKey getPrivateKey(String alias) {
        Own own = keys.get(alias);
        return own == null ? null : own.key;
    }
}
