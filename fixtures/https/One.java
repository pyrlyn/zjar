import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;

/** One connection: `get`, `proxy` or `socket`, the port, and a trust store and a key store with their passwords if there are any. */
public class One {
    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(args[1]);
        if (args.length > 2) System.setProperty("javax.net.ssl.trustStore", args[2]);
        if (args.length > 3) System.setProperty("javax.net.ssl.trustStorePassword", args[3]);
        if (args.length > 4) System.setProperty("javax.net.ssl.keyStore", args[4]);
        if (args.length > 5) System.setProperty("javax.net.ssl.keyStorePassword", args[5]);
        try {
            if (args[0].equals("who")) {
                System.out.println(new String(new URL("https://localhost:" + port + "/").openStream().readAllBytes()));
                return;
            }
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
