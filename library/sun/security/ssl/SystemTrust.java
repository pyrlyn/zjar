package sun.security.ssl;

import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import sun.security.util.Der;
import sun.security.x509.Purposes;
import sun.security.x509.X509CertImpl;

/** What macOS trusts. */
final class SystemTrust {
    private static final int WRONG_PURPOSE = -67609;

    private SystemTrust() {}

    static void check(X509Certificate[] chain, String how, boolean isServer) throws CertificateException {
        byte[][] all = new byte[chain.length][];
        for (int i = 0; i < all.length; i++) all[i] = chain[i].getEncoded();
        int code = check(Der.encode(Der.SEQUENCE, all), isServer);
        if (code == WRONG_PURPOSE) Purposes.check(chain[0], how, isServer, false);
        if (code != 0) throw (CertificateException) Names.untrusted(code).getCause();
    }

    static List<X509Certificate> roots() {
        byte[] all = new byte[roots(new byte[0])];
        roots(all);
        List<X509Certificate> roots = new ArrayList<>();
        try {
            for (Der one : new Der(all).parts()) {
                try {
                    roots.add(new X509CertImpl(one.encoded()));
                } catch (CertificateException e) {
                    // Java could not have it in its list.
                }
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return roots;
    }

    /** Certificates in a sequence. Returns 0 or an error of the system. */
    private static native int check(byte[] chain, boolean isServer);

    /** Writes a sequence of certificates if there is room, and returns its size. */
    private static native int roots(byte[] all);
}
