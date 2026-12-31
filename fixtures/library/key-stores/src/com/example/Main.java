package com.example;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509ExtendedTrustManager;
import javax.net.ssl.X509TrustManager;

/** Reads key stores and checks chains of certificates, all of them from `Gen`. */
public final class Main {
    private static final String[] WORDS = {"changeit", "wrong", "", null};

    private interface Action {
        Object run() throws Exception;
    }

    private Main() {}

    private static String causes(Throwable problem) {
        StringBuilder all = new StringBuilder();
        for (Throwable one = problem; one != null; one = one.getCause()) all.append(one == problem ? "" : " by ").append(one);
        return all.toString();
    }

    private static void show(String what, Action action) {
        try {
            System.out.println(what + ": " + action.run());
        } catch (Exception e) {
            System.out.println(what + ": " + causes(e));
        }
    }

    private static byte[] bytes(String name) throws IOException {
        try (InputStream in = Main.class.getResourceAsStream(name)) {
            return in.readAllBytes();
        }
    }

    private static String name(Certificate one) {
        return one == null ? "null" : ((X509Certificate) one).getSubjectX500Principal().getName();
    }

    private static KeyStore load(byte[] store, String type, String word) throws Exception {
        KeyStore all = KeyStore.getInstance(type);
        all.load(new ByteArrayInputStream(store), word == null ? null : word.toCharArray());
        return all;
    }

    private static Object show(KeyStore store, boolean hasDates) throws KeyStoreException {
        StringBuilder all = new StringBuilder(store.getType() + " " + store.size());
        for (String alias : Collections.list(store.aliases())) {
            all.append("\n  ").append(alias).append(store.isKeyEntry(alias) ? " key " : " ").append(store.isCertificateEntry(alias) ? "certificate " : "").append(name(store.getCertificate(alias)));
            Certificate[] chain = store.getCertificateChain(alias);
            if (chain != null) for (Certificate one : chain) all.append(" | ").append(name(one));
            all.append(" is ").append(store.getCertificateAlias(store.getCertificate(alias))).append(' ').append(store.containsAlias(alias.toUpperCase()));
            if (hasDates) all.append(' ').append(store.getCreationDate(alias).getTime());
        }
        return all;
    }

    private static Object trusted(KeyStore store, String kind) throws Exception {
        TrustManagerFactory factory = TrustManagerFactory.getInstance(kind);
        factory.init(store);
        TrustManager[] all = factory.getTrustManagers();
        StringBuilder names = new StringBuilder(factory.getAlgorithm() + " " + all.length + " " + (all[0] instanceof X509ExtendedTrustManager));
        for (X509Certificate one : ((X509TrustManager) all[0]).getAcceptedIssuers()) names.append(" | ").append(name(one));
        return names;
    }

    private static void stores() throws Exception {
        for (String name : new String[] {"jks", "aes", "aes-128", "old", "des", "clear", "empty"}) {
            byte[] store = bytes("/stores/" + name);
            for (String type : new String[] {"JKS", "pkcs12"}) {
                for (String word : WORDS) show(name + " as " + type + " with " + word, () -> show(load(store, type, word), name.equals("jks")));
            }
            for (String kind : new String[] {"PKIX", "SunX509"}) show(name + " trusted", () -> trusted(load(store, "JKS", "changeit"), kind));
        }
    }

    private static void damaged() throws Exception {
        for (String name : new String[] {"jks", "aes", "clear"}) {
            byte[] store = bytes("/stores/" + name);
            for (int size : new int[] {0, 3, 4, 20, store.length - 1}) show(name + " of " + (size < 21 ? "" + size : "all but one"), () -> load(Arrays.copyOf(store, size), "JKS", "changeit").size());
            byte[] longer = Arrays.copyOf(store, store.length + 5);
            show(name + " and more", () -> load(longer, "PKCS12", "changeit").size());
        }
        byte[] store = bytes("/stores/jks");
        store[store.length - 1] ^= 1;
        show("other sum", () -> load(store, "JKS", "changeit").size());
        show("other sum, not asked", () -> load(store, "JKS", null).size());
        store[7] = 3;
        show("version 3", () -> load(store, "JKS", null).size());
        store[7] = 2;
        store[15] = 9;
        show("unknown entry", () -> load(store, "JKS", null).size());
        show("text", () -> load("hello there".getBytes(), "PKCS12", null).size());
    }

    private static void calls() throws Exception {
        for (String type : new String[] {"jks", "PKCS12", "nope", ""}) show("type " + type, () -> KeyStore.getInstance(type).getType());
        show("default type", KeyStore::getDefaultType);
        show("default kind", TrustManagerFactory::getDefaultAlgorithm);
        show("kind nope", () -> TrustManagerFactory.getInstance("nope"));
        show("kind x.509", () -> TrustManagerFactory.getInstance("X.509").getAlgorithm());
        show("not begun", () -> TrustManagerFactory.getInstance("PKIX").getTrustManagers());
        KeyStore early = KeyStore.getInstance("JKS");
        show("early size", early::size);
        show("early names", early::aliases);
        show("early certificate", () -> early.getCertificate("x"));
        for (String kind : new String[] {"PKIX", "SunX509"}) show("early trust " + kind, () -> trusted(early, kind));
        for (String type : new String[] {"JKS", "PKCS12"}) {
            KeyStore store = load(bytes("/stores/" + (type.equals("JKS") ? "jks" : "aes")), type, "changeit");
            Certificate one = store.getCertificate("ROOT one");
            show(type + " missing", () -> store.getCertificate("no") + " " + store.getCertificateChain("no") + " " + store.getCreationDate("no") + " " + store.isKeyEntry("no") + store.isCertificateEntry("no") + store.containsAlias("no"));
            show(type + " alias null", () -> store.getCertificate(null));
            show(type + " certificate null", () -> store.getCertificateAlias(null));
            show(type + " set", () -> {
                store.setCertificateEntry("New One", one);
                return Collections.list(store.aliases());
            });
            show(type + " set over a key", () -> {
                store.setCertificateEntry("my leaf", one);
                return store.isKeyEntry("my leaf");
            });
            show(type + " delete", () -> {
                store.deleteEntry("NEW one");
                store.deleteEntry("no");
                return Collections.list(store.aliases());
            });
            show(type + " key of a certificate", () -> store.getKey("two", null));
            show(type + " delete while it goes on", () -> {
                Enumeration<String> all = store.aliases();
                String first = all.nextElement();
                store.deleteEntry(first);
                return first + " " + all.nextElement();
            });
        }
        KeyStore own = KeyStore.getInstance("PKCS12");
        own.load(null, null);
        show("nobody", () -> trusted(own, "PKIX"));
        X509TrustManager manager = manager(own, "SunX509");
        X509Certificate[] none = {};
        show("no chain", () -> {
            manager.checkServerTrusted(none, "RSA");
            return "trusted";
        });
        show("null", () -> {
            manager.checkClientTrusted(null, "RSA");
            return "trusted";
        });
    }

    private static X509TrustManager manager(KeyStore store, String kind) throws Exception {
        TrustManagerFactory factory = TrustManagerFactory.getInstance(kind);
        factory.init(store);
        return (X509TrustManager) factory.getTrustManagers()[0];
    }

    private static void chains() throws Exception {
        CertificateFactory factory = CertificateFactory.getInstance("X.509");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes("/chains")))) {
            while (in.readBoolean()) {
                String what = in.readUTF();
                KeyStore store = KeyStore.getInstance("JKS");
                store.load(null, null);
                for (int i = 0, count = in.readInt(); i < count; i++) store.setCertificateEntry("a" + i, factory.generateCertificate(new ByteArrayInputStream(in.readNBytes(in.readInt()))));
                X509Certificate[] sent = new X509Certificate[in.readInt()];
                for (int i = 0; i < sent.length; i++) sent[i] = (X509Certificate) factory.generateCertificate(new ByteArrayInputStream(in.readNBytes(in.readInt())));
                for (String kind : new String[] {"PKIX", "SunX509"}) {
                    show(what + " " + kind, () -> {
                        manager(store, kind).checkServerTrusted(sent, "ECDHE_ECDSA");
                        return "trusted";
                    });
                }
                if (what.startsWith("[")) continue;
                show(what + " client", () -> {
                    manager(store, "PKIX").checkClientTrusted(sent, "RSA");
                    return "trusted";
                });
                show(what + " with a key for RSA", () -> {
                    manager(store, "PKIX").checkServerTrusted(sent, "RSA");
                    return "trusted";
                });
            }
        }
    }

    public static void main(String[] args) throws Exception {
        stores();
        damaged();
        calls();
        chains();
    }
}
