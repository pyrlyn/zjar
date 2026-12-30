package sun.net.www.protocol.https;

import java.io.IOException;
import java.net.Proxy;
import java.net.URL;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocketFactory;
import sun.net.www.protocol.http.HttpURLConnection;
import sun.net.www.protocol.http.Layer;

/** The HTTP of an HttpsURLConnection. */
final class DelegateHttpsURLConnection extends HttpURLConnection {
    SSLSocketFactory factory;
    HostnameVerifier verifier;

    DelegateHttpsURLConnection(URL u, Proxy p) throws IOException {
        super(u, p);
    }

    protected Layer layer() {
        return new Secure(factory, verifier);
    }

    SSLSession secured() {
        return session();
    }
}
