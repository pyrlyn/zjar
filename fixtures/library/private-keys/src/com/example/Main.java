package com.example;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.Key;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Arrays;
import java.util.Collections;
import java.util.TreeSet;
import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.X509ExtendedKeyManager;
import javax.security.auth.x500.X500Principal;

/** Private keys: in key stores, from their encoding, and how a client of TLS finds the right one. `Gen` makes them. */
public final class Main {
    private static final char[] WORD = "changeit".toCharArray();

    private interface Action {
        Object run() throws Exception;
    }

    private Main() {}

    private static void show(String what, Action action) {
        try {
            Object one = action.run();
            System.out.println(what + ": " + (one instanceof Object[] all ? Arrays.toString(all) : one));
        } catch (Exception e) {
            StringBuilder all = new StringBuilder(what + ": " + e);
            for (Throwable cause = e.getCause(); cause != null; cause = cause.getCause()) all.append(" by ").append(cause);
            System.out.println(all);
        }
    }

    private static byte[] bytes(String name) throws IOException {
        try (InputStream in = Main.class.getResourceAsStream("/" + name)) {
            return in.readAllBytes();
        }
    }

    private static KeyStore load(String type) throws Exception {
        KeyStore store = KeyStore.getInstance(type);
        store.load(new ByteArrayInputStream(bytes(type)), WORD);
        return store;
    }

    private static String text(Key key) {
        if (key == null) return "null";
        String all = key.getAlgorithm() + " " + key.getFormat() + " " + Arrays.hashCode(key.getEncoded()) + " " + key.hashCode() + " " + key.toString().replaceAll("@[0-9a-f]+", "@");
        if (key instanceof RSAPrivateCrtKey one) {
            all += " " + one.getModulus() + " " + one.getPublicExponent() + " " + one.getPrivateExponent() + " " + one.getPrimeP() + " " + one.getPrimeQ() + " " + one.getPrimeExponentP() + " " + one.getPrimeExponentQ() + " " + one.getCrtCoefficient() + " " + one.getParams();
        }
        if (key instanceof ECPrivateKey one) all += " " + one.getS() + " " + one.getParams();
        return all;
    }

    private static void factories() throws Exception {
        for (String name : new String[] {"RSA", "ec", "nope", ""}) show("factory " + name, () -> KeyFactory.getInstance(name).getAlgorithm());
        for (String name : new String[] {"RSA", "secp256r1"}) {
            byte[] all = bytes(name + ".key");
            for (String kind : new String[] {"RSA", "EC"}) {
                KeyFactory factory = KeyFactory.getInstance(kind);
                show(name + " as " + kind, () -> text(factory.generatePrivate(new PKCS8EncodedKeySpec(all))));
                show(name + " cut as " + kind, () -> text(factory.generatePrivate(new PKCS8EncodedKeySpec(Arrays.copyOf(all, 40)))));
                show(name + " longer as " + kind, () -> text(factory.generatePrivate(new PKCS8EncodedKeySpec(Arrays.copyOf(all, all.length + 1)))));
            }
        }
        show("nothing", () -> KeyFactory.getInstance("RSA").generatePrivate(null));
        show("no bytes", () -> KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(new byte[0])));
        PrivateKey one = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(bytes("RSA.key")));
        PrivateKey same = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(bytes("RSA.key")));
        show("equal", () -> one.equals(same) + " " + one.equals(null) + " " + one.isDestroyed());
        show("destroy", () -> {
            one.destroy();
            return "done";
        });
    }

    private static void keys(KeyStore store) throws Exception {
        String type = store.getType();
        for (String name : new TreeSet<>(Collections.list(store.aliases()))) {
            show(type + " " + name, () -> text(store.getKey(name, WORD)));
            show(type + " " + name + " with another password", () -> text(store.getKey(name, "other".toCharArray())));
            show(type + " " + name + " without a password", () -> text(store.getKey(name, null)));
            show(type + " " + name + " as an entry", () -> {
                KeyStore.Entry entry = store.getEntry(name, name.equals("authority") ? null : new KeyStore.PasswordProtection(WORD));
                if (entry instanceof KeyStore.PrivateKeyEntry one) return one.getPrivateKey().equals(store.getKey(name, WORD)) + " " + one.getCertificateChain().length + " " + one.getCertificate().equals(store.getCertificate(name));
                return ((KeyStore.TrustedCertificateEntry) entry).getTrustedCertificate().equals(store.getCertificate(name));
            });
            show(type + " " + name + " is", () -> store.entryInstanceOf(name, KeyStore.PrivateKeyEntry.class) + " " + store.entryInstanceOf(name, KeyStore.TrustedCertificateEntry.class));
        }
        show(type + " entry without a password", () -> store.getEntry("client", null));
        show(type + " entry that is not there", () -> store.getEntry("nobody", null));
        KeyStore made = KeyStore.getInstance(type);
        made.load(null, null);
        Key key = store.getKey("p256", WORD);
        Certificate[] chain = store.getCertificateChain("p256");
        char[] word = "own".toCharArray();
        made.setKeyEntry("Own", key, word, chain);
        word[0] = 'x';
        show(type + " own", () -> made.getKey("own", "own".toCharArray()).equals(key) + " " + Arrays.equals(made.getCertificateChain("OWN"), chain) + " " + made.isKeyEntry("own"));
        show(type + " own with another password", () -> made.getKey("own", word));
        show(type + " no chain", () -> {
            made.setKeyEntry("bad", key, word, new Certificate[0]);
            return "set";
        });
        show(type + " other order", () -> {
            made.setKeyEntry("bad", key, word, new Certificate[] {chain[1], chain[0]});
            return "set";
        });
        show(type + " no password", () -> {
            made.setKeyEntry("open", key, null, chain);
            return made.getKey("open", null).equals(key);
        });
        show(type + " entries", () -> {
            made.setEntry("entry", new KeyStore.PrivateKeyEntry((PrivateKey) key, chain), new KeyStore.PasswordProtection(WORD));
            made.setEntry("other", new KeyStore.TrustedCertificateEntry(chain[1]), null);
            return new TreeSet<>(Collections.list(made.aliases())) + " " + made.getKey("entry", WORD).equals(key);
        });
        show(type + " key of another kind", () -> new KeyStore.PrivateKeyEntry((PrivateKey) key, store.getCertificateChain("client")));
    }

    private static Object sorted(String[] all) {
        return all == null ? null : new TreeSet<>(Arrays.asList(all));
    }

    private static void managers(KeyStore store) throws Exception {
        Principal[] known = {new X500Principal("CN=Authority")};
        Principal[] unknown = {new X500Principal("CN=Nobody")};
        for (String algorithm : new String[] {"SunX509", "PKIX"}) {
            String what = store.getType() + " " + algorithm;
            show(what + " with another password", () -> {
                KeyManagerFactory factory = KeyManagerFactory.getInstance(algorithm);
                factory.init(store, "other".toCharArray());
                return factory.getKeyManagers().length;
            });
            KeyManagerFactory factory = KeyManagerFactory.getInstance(algorithm);
            show(what + " early", factory::getKeyManagers);
            factory.init(store, WORD);
            KeyManager[] all = factory.getKeyManagers();
            X509ExtendedKeyManager manager = (X509ExtendedKeyManager) all[0];
            System.out.println(what + ": " + factory.getAlgorithm() + " " + all.length);
            for (Principal[] issuers : new Principal[][] {null, known, unknown}) {
                String from = " from " + (issuers == null ? "anybody" : issuers[0].getName());
                for (String type : new String[] {"RSA", "EC", "EC_EC", "RSA_EC", "RSA_RSA", "DSA", null}) {
                    show(what + " clients " + type + from, () -> sorted(manager.getClientAliases(type, issuers)));
                    show(what + " servers " + type + from, () -> sorted(manager.getServerAliases(type, issuers)));
                    // A hash table of names has the same order in each run.
                    show(what + " server " + type + from, () -> manager.chooseServerAlias(type, issuers, null));
                }
                for (String[] types : new String[][] {{"RSA"}, {"EC"}, {"EC", "RSA"}, {"RSA", "EC"}, {"DSA", "RSA"}, {"RSA", null}, {}, null}) {
                    show(what + " choice " + Arrays.toString(types) + from, () -> manager.chooseClientAlias(types, issuers, null));
                }
            }
            for (String name : new String[] {"client", "Client", "1.0.client", "7.0.p384", "1.1.client", "1.0.", "authority", "", null}) {
                show(what + " chain of " + name, () -> {
                    X509Certificate[] chain = manager.getCertificateChain(name);
                    return chain == null ? null : chain.length + " " + chain[0].getSubjectX500Principal();
                });
                show(what + " key of " + name, () -> {
                    PrivateKey key = manager.getPrivateKey(name);
                    return key == null ? null : key.getAlgorithm() + " " + key.hashCode();
                });
            }
        }
    }

    public static void main(String[] args) throws Exception {
        factories();
        for (String type : new String[] {"JKS", "PKCS12"}) {
            KeyStore store = load(type);
            keys(store);
            managers(store);
        }
        for (String name : new String[] {"SunX509", "NewSunX509", "PKIX", "nope"}) show("managers " + name, () -> KeyManagerFactory.getInstance(name).getAlgorithm());
        show("default managers", KeyManagerFactory::getDefaultAlgorithm);
        show("no store", () -> {
            KeyManagerFactory factory = KeyManagerFactory.getInstance("SunX509");
            factory.init(null, null);
            return ((X509ExtendedKeyManager) factory.getKeyManagers()[0]).getClientAliases("RSA", null);
        });
    }
}
