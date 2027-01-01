import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.net.URL;
import java.security.KeyStore;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.X509KeyManager;

/** Clients that say who they are: a trust store, a key store, and a port where the server needs to know it and one where it does not. */
public class Keys {
    private static final char[] PASSWORD = "password".toCharArray();

    /** Shows what it is asked for, and lets another one answer unless it has an answer of its own. */
    private static final class Own implements X509KeyManager {
        /** One for all, since a manager in a field of a manager could be itself. */
        static X509KeyManager other;
        private final String how;

        Own(X509KeyManager all, String how) {
            other = all;
            this.how = how;
        }

        @Override
        public String chooseClientAlias(String[] types, Principal[] issuers, Socket socket) {
            String name = switch (how) {
                case "as it is" -> other.chooseClientAlias(types, issuers, socket);
                case "null" -> null;
                case "fails" -> throw new IllegalStateException("no choice");
                default -> how;
            };
            // The types depend on what the server takes, and their names on the version of Java.
            System.out.println("  choose " + Arrays.asList(types).contains("RSA") + Arrays.asList(types).contains("EC") + " " + Arrays.toString(issuers) + " " + (socket instanceof SSLSocket) + " " + name);
            return name;
        }

        @Override
        public X509Certificate[] getCertificateChain(String alias) {
            X509Certificate[] chain = other.getCertificateChain(alias);
            System.out.println("  chain " + alias + " " + (chain == null ? "null" : chain.length));
            return chain;
        }

        @Override
        public PrivateKey getPrivateKey(String alias) {
            PrivateKey key = other.getPrivateKey(alias);
            System.out.println("  key " + alias + " " + (key == null ? "null" : key.getAlgorithm()));
            return key;
        }

        @Override
        public String[] getClientAliases(String type, Principal[] issuers) {
            return other.getClientAliases(type, issuers);
        }

        @Override
        public String[] getServerAliases(String type, Principal[] issuers) {
            return other.getServerAliases(type, issuers);
        }

        @Override
        public String chooseServerAlias(String type, Principal[] issuers, Socket socket) {
            return other.chooseServerAlias(type, issuers, socket);
        }
    }

    private static X509KeyManager manager(String algorithm, KeyStore store) throws Exception {
        KeyManagerFactory factory = KeyManagerFactory.getInstance(algorithm);
        factory.init(store, PASSWORD);
        return (X509KeyManager) factory.getKeyManagers()[0];
    }

    /** The names of the client, and what the server calls it. */
    private static String who(int port, X509KeyManager manager) throws Exception {
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(manager == null ? null : new KeyManager[] {manager}, null, null);
        String local;
        try (SSLSocket one = (SSLSocket) context.getSocketFactory().createSocket("localhost", port)) {
            one.startHandshake();
            SSLSession session = one.getSession();
            Certificate[] chain = session.getLocalCertificates();
            local = (chain == null ? "null" : chain.length) + " " + session.getLocalPrincipal();
            one.getOutputStream().write("GET / HTTP/1.1\r\n\r\n".getBytes());
            String answer = new String(one.getInputStream().readAllBytes());
            local += " " + answer.substring(answer.lastIndexOf('\n') + 1);
        }
        HttpsURLConnection web = (HttpsURLConnection) new URL("https://localhost:" + port + "/").openConnection();
        web.setSSLSocketFactory(context.getSocketFactory());
        web.connect();
        local += " " + web.getLocalPrincipal() + " " + (web.getLocalCertificates() == null);
        return local + " " + new String(web.getInputStream().readAllBytes());
    }

    private static void show(String what, int port, X509KeyManager manager) {
        try {
            System.out.println(what + ": " + who(port, manager));
        } catch (Exception e) {
            System.out.println(what + ": " + e + " by " + e.getCause());
        }
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("javax.net.ssl.trustStore", args[0]);
        int needed = Integer.parseInt(args[2]);
        int wanted = Integer.parseInt(args[3]);
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream in = new FileInputStream(args[1])) {
            store.load(in, PASSWORD);
        }
        for (String algorithm : new String[] {"SunX509", "PKIX"}) {
            X509KeyManager all = manager(algorithm, store);
            show(algorithm + " needed", needed, new Own(all, "as it is"));
            show(algorithm + " wanted", wanted, all);
        }
        X509KeyManager simple = manager("SunX509", store);
        for (String how : new String[] {"rsa", "ec"}) show(how, needed, new Own(simple, how));
        for (String how : new String[] {"null", "nobody"}) show(how, wanted, new Own(simple, how));
        show("fails", needed, new Own(simple, "fails"));
        show("no manager", wanted, null);
        // Java says that the pipe is broken, and macOS what the server says.
        for (String how : new String[] {"null", "stranger"}) {
            try {
                System.out.println(who(needed, new Own(simple, how)));
            } catch (IOException e) {
                System.out.println(how + " is not enough");
            }
        }
        KeyStore made = KeyStore.getInstance("JKS");
        made.load(null, null);
        made.setKeyEntry("made", store.getKey("ec", PASSWORD), PASSWORD, store.getCertificateChain("ec"));
        show("made", needed, new Own(manager("SunX509", made), "as it is"));
    }
}
