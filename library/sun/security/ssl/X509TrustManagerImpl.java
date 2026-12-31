package sun.security.ssl;

import java.net.Socket;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.X509ExtendedTrustManager;
import sun.security.util.Der;
import sun.security.x509.Chains;
import sun.security.x509.Paths;
import sun.security.x509.Purposes;

/** Trusts the certificates of a key store, or those of the system. */
final class X509TrustManagerImpl extends X509ExtendedTrustManager {
    /** Null for those of the system. */
    private final List<X509Certificate> trusted;
    private final boolean isSimple;

    X509TrustManagerImpl(Collection<X509Certificate> trusted, boolean isSimple) {
        this.isSimple = isSimple;
        this.trusted = trusted == null ? null : new ArrayList<>();
        // A hash set could form a circle with the sets in a certificate, as far as zjar sees.
        if (trusted != null) for (X509Certificate one : trusted) if (!this.trusted.contains(one)) this.trusted.add(one);
        if (trusted == null) return;
        // The first one with a name can decide, so they are in the order of Java's hash set.
        int size = 16;
        while (4 * this.trusted.size() > 3 * size) size *= 2;
        int most = size - 1;
        this.trusted.sort(Comparator.comparingInt(one -> (one.hashCode() ^ one.hashCode() >>> 16) & most));
    }

    boolean isOfSystem() {
        return trusted == null;
    }

    private void check(X509Certificate[] chain, String how, boolean isServer) throws CertificateException {
        if (chain == null || chain.length == 0) throw new IllegalArgumentException("null or zero-length certificate chain");
        if (how == null || how.isEmpty()) throw new IllegalArgumentException("null or zero-length authentication type");
        if (trusted == null) {
            SystemTrust.check(chain, how, isServer);
            return;
        }
        X509Certificate[] path = isSimple ? Chains.check(chain, trusted) : Paths.check(chain, trusted);
        // Nobody asks what a certificate is for that is trusted itself.
        if (path.length > 1) Purposes.check(path[0], how, isServer, isSimple);
    }

    /** As in Java, this one checks the name too. */
    private void check(X509Certificate[] chain, String how, Socket socket, boolean isServer) throws CertificateException {
        check(chain, how, isServer);
        if (!(socket instanceof javax.net.ssl.SSLSocket one) || !socket.isConnected()) return;
        if (!(one instanceof SSLSocketImpl its)) throw Der.stop("a socket of the program for a trust manager");
        its.checkName(chain[0]);
    }

    @Override
    public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
        check(chain, authType, false);
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
        check(chain, authType, true);
    }

    @Override
    public X509Certificate[] getAcceptedIssuers() {
        return (trusted == null ? SystemTrust.roots() : trusted).toArray(new X509Certificate[0]);
    }

    @Override
    public void checkClientTrusted(X509Certificate[] chain, String authType, Socket socket) throws CertificateException {
        check(chain, authType, socket, false);
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType, Socket socket) throws CertificateException {
        check(chain, authType, socket, true);
    }

    @Override
    public void checkClientTrusted(X509Certificate[] chain, String authType, SSLEngine engine) throws CertificateException {
        check(chain, authType, false);
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType, SSLEngine engine) throws CertificateException {
        check(chain, authType, true);
    }
}
