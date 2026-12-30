package sun.net.www.protocol.https;

import java.io.IOException;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;

public class Handler extends sun.net.www.protocol.http.Handler {
    protected int getDefaultPort() {
        return 443;
    }

    protected URLConnection openConnection(URL u, Proxy p) throws IOException {
        return new HttpsURLConnectionImpl(u, p);
    }
}
