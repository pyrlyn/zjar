package javax.net.ssl;

import java.net.Socket;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;

/** For a program that gives no other one. */
final class NoTrustManager extends X509ExtendedTrustManager {
    private static CertificateException no() {
        return new CertificateException("No X509TrustManager implementation available");
    }

    public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
        throw no();
    }

    public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
        throw no();
    }

    public X509Certificate[] getAcceptedIssuers() {
        return new X509Certificate[0];
    }

    public void checkClientTrusted(X509Certificate[] chain, String authType, Socket socket) throws CertificateException {
        throw no();
    }

    public void checkServerTrusted(X509Certificate[] chain, String authType, Socket socket) throws CertificateException {
        throw no();
    }

    public void checkClientTrusted(X509Certificate[] chain, String authType, SSLEngine engine) throws CertificateException {
        throw no();
    }

    public void checkServerTrusted(X509Certificate[] chain, String authType, SSLEngine engine) throws CertificateException {
        throw no();
    }
}
