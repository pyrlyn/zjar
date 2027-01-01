package javax.net.ssl;

import java.net.HttpURLConnection;
import java.net.URL;
import java.security.Principal;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Optional;

public abstract class HttpsURLConnection extends HttpURLConnection {
    /** It is asked only if the certificate is for another name. */
    private static class DefaultHostnameVerifier implements HostnameVerifier {
        public boolean verify(String hostname, SSLSession session) {
            return false;
        }
    }

    private static HostnameVerifier defaultHostnameVerifier = new DefaultHostnameVerifier();
    private static SSLSocketFactory defaultSSLSocketFactory;

    protected HostnameVerifier hostnameVerifier = defaultHostnameVerifier;
    private SSLSocketFactory sslSocketFactory = getDefaultSSLSocketFactory();

    protected HttpsURLConnection(URL url) {
        super(url);
    }

    public abstract String getCipherSuite();

    public abstract Certificate[] getLocalCertificates();

    public abstract Certificate[] getServerCertificates() throws SSLPeerUnverifiedException;

    public Principal getPeerPrincipal() throws SSLPeerUnverifiedException {
        return ((X509Certificate) getServerCertificates()[0]).getSubjectX500Principal();
    }

    public Principal getLocalPrincipal() {
        Certificate[] all = getLocalCertificates();
        return all == null ? null : ((X509Certificate) all[0]).getSubjectX500Principal();
    }

    public Optional<SSLSession> getSSLSession() {
        throw new UnsupportedOperationException();
    }

    public static void setDefaultHostnameVerifier(HostnameVerifier v) {
        if (v == null) throw new IllegalArgumentException("no default HostnameVerifier specified");
        defaultHostnameVerifier = v;
    }

    public static HostnameVerifier getDefaultHostnameVerifier() {
        return defaultHostnameVerifier;
    }

    public void setHostnameVerifier(HostnameVerifier v) {
        if (v == null) throw new IllegalArgumentException("no HostnameVerifier specified");
        hostnameVerifier = v;
    }

    public HostnameVerifier getHostnameVerifier() {
        return hostnameVerifier;
    }

    public static void setDefaultSSLSocketFactory(SSLSocketFactory sf) {
        if (sf == null) throw new IllegalArgumentException("no default SSLSocketFactory specified");
        defaultSSLSocketFactory = sf;
    }

    public static SSLSocketFactory getDefaultSSLSocketFactory() {
        if (defaultSSLSocketFactory == null) defaultSSLSocketFactory = (SSLSocketFactory) SSLSocketFactory.getDefault();
        return defaultSSLSocketFactory;
    }

    public void setSSLSocketFactory(SSLSocketFactory sf) {
        if (sf == null) throw new IllegalArgumentException("no SSLSocketFactory specified");
        sslSocketFactory = sf;
    }

    public SSLSocketFactory getSSLSocketFactory() {
        return sslSocketFactory;
    }
}
