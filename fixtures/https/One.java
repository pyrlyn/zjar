import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;

/** One connection: `get`, `proxy`, `manager` or `socket`, the port, and a trust store with its password if there is one. */
public class One {
    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(args[1]);
        if (args.length > 2) System.setProperty("javax.net.ssl.trustStore", args[2]);
        if (args.length > 3) System.setProperty("javax.net.ssl.trustStorePassword", args[3]);
        try {
            if (args[0].equals("manager")) SSLContext.getInstance("TLS").init(null, new TrustManager[] {new TrustManager() {}}, null);
            if (args[0].equals("socket")) {
                try (var one = SSLSocketFactory.getDefault().createSocket("localhost", port)) {
                    one.getOutputStream().write('x');
                    System.out.println(one.getInputStream().read());
                }
                return;
            }
            URL url = new URL("https://localhost:" + port + "/");
            Proxy proxy = args[0].equals("proxy") ? new Proxy(Proxy.Type.HTTP, new InetSocketAddress("localhost", port)) : Proxy.NO_PROXY;
            System.out.println(((HttpsURLConnection) url.openConnection(proxy)).getResponseCode());
        } catch (Exception e) {
            System.out.println(e);
        }
    }
}
