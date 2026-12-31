package com.example;

import java.io.IOException;
import java.net.Socket;
import java.net.URL;
import java.security.GeneralSecurityException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Date;
import java.util.StringJoiner;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedTrustManager;
import javax.net.ssl.X509TrustManager;

/** A program that decides itself which certificates it trusts, and what it sees of them. */
final class Trusts {
    private static final String[] STORES = {"good", "other", "names", "old", "unknown", "forged"};

    private Trusts() {}

    private static class Plain implements X509TrustManager {
        final String how;

        Plain(String how) {
            this.how = how;
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String type) {
            System.out.println("  a client");
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String type) throws CertificateException {
            asked("plain", chain, type);
        }

        void asked(String who, X509Certificate[] chain, String type) throws CertificateException {
            StringJoiner names = new StringJoiner(", ", "[", "]");
            for (X509Certificate one : chain) names.add(one.getSubjectX500Principal().getName());
            // Java has no name for it with TLS 1.3.
            System.out.println("  " + who + " " + how + " " + names + " " + type.replaceAll("ECDHE_RSA|UNKNOWN", "TYPE"));
            switch (how) {
                case "no" -> throw new CertificateException("no");
                case "cause" -> throw new CertificateException("with a cause", new IOException("it"));
                case "nothing" -> throw new CertificateException();
                case "expired" -> chain[0].checkValidity(new Date(0));
                case "state" -> throw new IllegalStateException("state");
                case "verify" -> {
                    try {
                        chain[0].verify(chain[chain.length - 1].getPublicKey());
                        System.out.println("  verified");
                    } catch (GeneralSecurityException e) {
                        throw new CertificateException(e);
                    }
                }
                default -> { }
            }
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            if (how.equals("issuers")) throw new IllegalStateException("issuers");
            return how.equals("null") ? null : new X509Certificate[0];
        }
    }

    /** One that also does what else Java checks, such as the name. */
    private static final class Full extends X509ExtendedTrustManager {
        private final Plain plain;

        Full(String how) {
            plain = new Plain(how);
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String type) {
            System.out.println("  a client");
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String type) throws CertificateException {
            plain.asked("without a socket", chain, type);
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String type, Socket socket) {
            System.out.println("  a client");
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String type, Socket socket) throws CertificateException {
            System.out.println("  " + (socket instanceof SSLSocket) + " " + socket.isConnected() + " " + socket.isClosed());
            plain.asked("full", chain, type);
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String type, SSLEngine engine) {
            System.out.println("  a client");
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String type, SSLEngine engine) {
            System.out.println("  an engine");
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }

    private static SSLContext context(TrustManager... all) throws GeneralSecurityException {
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, all, null);
        return context;
    }

    private static void web(String what, SSLContext context, int port, HostnameVerifier verifier) {
        Main.show(what, () -> {
            HttpsURLConnection one = Main.to(port, "/");
            one.setSSLSocketFactory(context.getSocketFactory());
            if (verifier != null) one.setHostnameVerifier(verifier);
            int code = one.getResponseCode();
            var peer = one.getServerCertificates();
            SSLSession session = one.getSSLSession().get();
            var same = session.getPeerCertificates();
            return code + " " + peer.length + " " + peer[0].getType() + " " + one.getPeerPrincipal() + " " + one.getLocalPrincipal() + " " + Arrays.toString(one.getLocalCertificates())
                    + " " + session.getPeerPrincipal() + " " + same[0].equals(peer[0]) + " " + (same == session.getPeerCertificates()) + " " + session.getLocalPrincipal() + " " + Arrays.toString(session.getLocalCertificates());
        });
    }

    private static void socket(String what, SSLContext context, int port, String identification, boolean over) {
        Main.show(what, () -> {
            Socket under = over ? new Socket("localhost", port) : null;
            SSLSocket one = (SSLSocket) (over ? context.getSocketFactory().createSocket(under, "localhost", port, true) : context.getSocketFactory().createSocket("localhost", port));
            try (one) {
                if (identification != null) {
                    SSLParameters parameters = one.getSSLParameters();
                    parameters.setEndpointIdentificationAlgorithm(identification);
                    one.setSSLParameters(parameters);
                }
                one.startHandshake();
                SSLSession session = one.getSession();
                return session.getPeerPrincipal().getName() + " " + session.getPeerCertificates().length;
            } finally {
                System.out.println("  closed " + one.isClosed());
            }
        });
    }

    static void all(int[] ports) throws Exception {
        for (String how : new String[] {"all", "no", "cause", "nothing", "expired", "state", "verify", "issuers", "null"}) {
            web("plain " + how, context(new Plain(how)), ports[0], null);
            web("full " + how, context(new Full(how)), ports[0], null);
            socket("socket " + how, context(new Plain(how)), ports[7], null, false);
            socket("full socket " + how, context(new Full(how)), ports[7], "HTTPS", true);
        }
        for (int i = 0; i < STORES.length; i++) {
            // Java goes on with the session of an earlier connection of the same context, and does not ask again.
            web(STORES[i], context(new Plain("all")), ports[i], null);
            web(STORES[i] + " for any name", context(new Plain("all")), ports[i], (host, session) -> {
                try {
                    System.out.println("  verifier " + host + " " + session.getPeerPrincipal() + " " + session.getPeerCertificates().length);
                } catch (SSLPeerUnverifiedException e) {
                    System.out.println(e);
                }
                return true;
            });
            web(STORES[i] + " for no name", context(new Plain("all")), ports[i], (host, session) -> false);
            web(STORES[i] + " full", context(new Full("all")), ports[i], null);
            for (String identification : new String[] {null, "", "HTTPS", "ldaps", "other"}) socket(STORES[i] + " " + identification, context(new Plain("all")), ports[i], identification, false);
        }
        TrustManager none = new TrustManager() { };
        web("an empty array", context(), ports[0], null);
        web("another kind", context(none), ports[0], null);
        web("no array", context((TrustManager[]) null), ports[0], null);
        web("nothing in it", context((TrustManager) null), ports[0], null);
        web("the second one", context(none, null, new Plain("all"), new Plain("no")), ports[0], null);
        web("the first one", context(new Plain("no"), new Plain("all")), ports[0], null);
        SSLSession before = ((SSLSocket) context(new Plain("all")).getSocketFactory().createSocket()).getSession();
        Main.show("principal before", before::getPeerPrincipal);
        Main.show("certificates before", before::getPeerCertificates);
        Main.show("own before", () -> before.getLocalPrincipal() + " " + before.getLocalCertificates());
        HttpsURLConnection connection = Main.to(ports[0], "/");
        Main.show("server before", connection::getServerCertificates);
        Main.show("peer before", connection::getPeerPrincipal);
        Main.show("own of the connection before", connection::getLocalPrincipal);
        Main.show("certificates of the connection before", connection::getLocalCertificates);
    }
}
