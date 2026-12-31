import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.Set;
import java.util.StringJoiner;
import java.util.concurrent.ConcurrentHashMap;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;

/** What `fixtures/https` talks to. Writes its ports to the second file once it can answer, and ends with its input. */
public class Server {
    private static final Set<String> used = ConcurrentHashMap.newKeySet();
    private static final char[] PASSWORD = "password".toCharArray();

    private static SSLContext context(Path stores, String name) throws Exception {
        KeyStore store = KeyStore.getInstance("JKS");
        try (InputStream in = new FileInputStream(stores.resolve(name + ".jks").toFile())) {
            store.load(in, PASSWORD);
        }
        KeyManagerFactory keys = KeyManagerFactory.getInstance("SunX509");
        keys.init(store, PASSWORD);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(keys.getKeyManagers(), null, null);
        return context;
    }

    private static int web(HttpServer server) {
        server.createContext("/", exchange -> {
            byte[] asked = exchange.getRequestBody().readAllBytes();
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/moved")) exchange.getResponseHeaders().set("Location", "/there");
            if (path.equals("/plain")) exchange.getResponseHeaders().set("Location", "http://localhost:1/");
            // The first time there is another way, and then an answer.
            boolean elsewhere = path.startsWith("/use/") && used.add(path);
            if (elsewhere) exchange.getResponseHeaders().set("Location", "https://localhost:" + path.substring(5) + "/");
            byte[] text = path.equals("/large") ? new byte[300_000] : (exchange.getRequestMethod() + " " + path + " " + new String(asked)).getBytes();
            exchange.sendResponseHeaders(elsewhere ? 305 : path.equals("/moved") || path.equals("/plain") ? 302 : path.equals("/gone") ? 404 : 200, text.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(text);
            }
        });
        server.start();
        return server.getAddress().getPort();
    }

    private static int secure(Path stores, String name) throws Exception {
        HttpsServer server = HttpsServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setHttpsConfigurator(new HttpsConfigurator(context(stores, name)));
        return web(server);
    }

    interface Talk {
        void with(Socket one) throws IOException;
    }

    private static int listen(ServerSocket server, Talk talk) {
        Thread thread = new Thread(() -> {
            while (true) {
                try {
                    Socket one = server.accept();
                    Thread with = new Thread(() -> {
                        try {
                            talk.with(one);
                        } catch (IOException e) {
                            // The program is done with it.
                        }
                    });
                    with.setDaemon(true);
                    with.start();
                } catch (IOException e) {
                    return;
                }
            }
        });
        thread.setDaemon(true);
        thread.start();
        return server.getLocalPort();
    }

    private static void echo(Socket one) throws IOException {
        InputStream in = one.getInputStream();
        byte[] some = new byte[4096];
        for (int count = in.read(some); count >= 0; count = in.read(some)) {
            if (some[0] == '!') break;
            one.getOutputStream().write(some, 0, count);
        }
        one.close();
    }

    private static ServerSocket plain() throws IOException {
        return new ServerSocket(0, 0, InetAddress.getLoopbackAddress());
    }

    private static ServerSocket safe(Path stores, String name) throws Exception {
        return context(stores, name).getServerSocketFactory().createServerSocket(0, 0, InetAddress.getLoopbackAddress());
    }

    public static void main(String[] args) throws Exception {
        Path stores = Path.of(args[0]);
        StringJoiner ports = new StringJoiner(" ", "", "\n");
        for (String name : new String[] {"good", "other", "names", "old", "unknown", "forged"}) ports.add("" + secure(stores, name));
        HttpServer open = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        ports.add("" + web(open));
        ports.add("" + listen(safe(stores, "good"), Server::echo));
        // Says nothing, and ends without a word.
        ports.add("" + listen(plain(), one -> one.getInputStream().readAllBytes()));
        ports.add("" + listen(plain(), one -> {
            one.shutdownOutput();
            one.getInputStream().readAllBytes();
            one.close();
        }));
        SSLServerSocket newest = (SSLServerSocket) safe(stores, "good");
        newest.setEnabledProtocols(new String[] {"TLSv1.3"});
        ports.add("" + listen(newest, Server::echo));
        Path file = Path.of(args[1]);
        Path part = Path.of(args[1] + ".part");
        Files.writeString(part, ports.toString());
        Files.move(part, file);
        System.in.readAllBytes();
        System.exit(0);
    }
}
