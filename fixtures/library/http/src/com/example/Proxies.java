package com.example;

import static com.example.Main.all;
import static com.example.Main.ok;
import static com.example.Main.open;
import static com.example.Main.show;
import static com.example.Main.text;
import static com.example.Main.write;

import java.io.IOException;
import java.net.Authenticator;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.net.URL;
import java.util.List;

/** Connections through a proxy, and with a password. */
final class Proxies {
    private Proxies() {}

    private static HttpURLConnection far(String address) throws IOException {
        return (HttpURLConnection) new URL(address).openConnection();
    }

    static void run(Server server) throws Exception {
        ProxySelector first = ProxySelector.getDefault();
        try {
            proxies(server);
        } finally {
            ProxySelector.setDefault(first);
            for (String name : new String[] {"http.proxyHost", "http.proxyPort", "http.nonProxyHosts", "http.agent"}) System.clearProperty(name);
        }
        try {
            passwords(server);
        } finally {
            Authenticator.setDefault(null);
        }
    }

    private static void proxies(Server server) throws Exception {
        ProxySelector first = ProxySelector.getDefault();
        for (String place : new String[] {"http://a/", "https://a/", "ftp://a/", "socket://a:1", "file:/a", "http:a", "http://a b/"}) {
            show("select " + place, () -> first.select(new URI(place)));
        }
        show("select null", () -> first.select(null));
        Main.run("failed", () -> first.connectFailed(new URI("http://a/"), new InetSocketAddress(1), new IOException()));
        Main.run("failed null", () -> first.connectFailed(null, null, null));
        InetSocketAddress place = new InetSocketAddress("127.0.0.1", server.port);
        server.put("http://far.example/a?b", ok("from far"));
        server.put("http://far.example/", ok("root"));
        HttpURLConnection named = (HttpURLConnection) new URL("http://far.example/a?b#c").openConnection(new Proxy(Proxy.Type.HTTP, place));
        all("named", named);
        System.setProperty("http.proxyHost", "127.0.0.1");
        System.setProperty("http.proxyPort", "" + server.port);
        System.setProperty("http.agent", "me/1");
        for (String host : new String[] {"a", "localhost", "127.0.0.1", "127.1.1.1", "[::1]", "0.0.0.0", "x.example", "example"}) show("for " + host, () -> first.select(new URI("http://" + host + "/")));
        show("https", () -> first.select(new URI("https://a/")));
        for (String without : new String[] {"", "a", "*.example|b*", "*", "A", "127.*"}) {
            System.setProperty("http.nonProxyHosts", without);
            for (String host : new String[] {"a", "x.example", "example", "bc", "127.0.0.1", "localhost"}) show("[" + without + "] " + host, () -> first.select(new URI("http://" + host + "/")).get(0).type());
        }
        System.clearProperty("http.nonProxyHosts");
        System.setProperty("http.proxyPort", "x");
        show("bad port", () -> first.select(new URI("http://a/")));
        System.setProperty("http.proxyPort", "");
        show("no port", () -> first.select(new URI("http://a/")));
        System.setProperty("http.proxyPort", "" + server.port);
        all("by property", far("http://far.example"));
        HttpURLConnection post = far("http://far.example:80/a?b");
        post.setDoOutput(true);
        write(post, "data");
        all("post", post);
        ProxySelector.setDefault(new ProxySelector() {
            public List<Proxy> select(URI uri) {
                System.out.println("select " + server.clean(uri.toString()));
                return List.of(new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", 1)), new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", server.port)));
            }

            public void connectFailed(URI uri, SocketAddress address, IOException problem) {
                System.out.println("failed " + uri + " " + address + " " + problem);
            }
        });
        server.put("http://far.example/go", "HTTP/1.1 302 Go\r\nLocation: http://near.example/x\r\nContent-Length: 0\r\n\r\n");
        server.put("http://near.example/x", ok("near"));
        all("selected", far("http://far.example/go"));
        ProxySelector.setDefault(ProxySelector.of(place));
        show("of", () -> ProxySelector.getDefault().select(new URI("http://a/")));
        show("of", () -> ProxySelector.getDefault().select(new URI("ftp://a/")));
        show("of null", () -> ProxySelector.of(null).select(new URI("http://a/")));
        all("of", far("http://far.example/"));
        ProxySelector.setDefault(null);
        show("null", ProxySelector::getDefault);
        server.put("/", ok("fine"));
        all("none", open("/"));
    }

    /** Says what it was asked. */
    private static final class Words extends Authenticator {
        private final String[] words;
        private int next;

        Words(String... words) {
            this.words = words;
        }

        protected PasswordAuthentication getPasswordAuthentication() {
            System.out.println("asked " + getRequestingHost() + " " + getRequestingSite() + " " + (getRequestingPort() > 1024) + " " + getRequestingProtocol() + " " + getRequestingPrompt() + " " + getRequestingScheme() + " " + Main.server.clean("" + getRequestingURL()) + " " + getRequestorType());
            String word = next < words.length ? words[next++] : null;
            return word == null ? null : new PasswordAuthentication("me", word.toCharArray());
        }
    }

    private static void passwords(Server server) throws Exception {
        String no = "HTTP/1.1 401 No\r\nWWW-Authenticate: Basic realm=\"The place\"\r\nContent-Length: 2\r\n\r\nno";
        server.put("/in/a", no, ok("in"));
        all("without", open("/in/a"));
        Authenticator.setDefault(new Words("right"));
        server.put("/in/a", no, ok("in"));
        all("with", open("/in/a"));
        server.put("/in/b", ok("in"));
        all("beside", open("/in/b"));
        server.put("/out", ok("out"));
        all("outside", open("/out"));
        Authenticator.setDefault(new Words());
        String other = no.replace("The place", "Other");
        server.put("/other", other);
        all("nobody", open("/other"));
        Authenticator.setDefault(new Words("a", "b", "c"));
        server.put("/other", other, other, ok("third"));
        all("third", open("/other"));
        String post = no.replace("The place", "Post");
        server.put("/post", post, ok("posted"));
        HttpURLConnection written = open("/post");
        written.setDoOutput(true);
        write(written, "data");
        Authenticator.setDefault(new Words("d"));
        all("post", written);
        String stream = no.replace("The place", "Stream");
        server.put("/stream", stream, ok("streamed"));
        HttpURLConnection streamed = open("/stream");
        streamed.setDoOutput(true);
        streamed.setFixedLengthStreamingMode(4);
        write(streamed, "data");
        show("stream", streamed::getInputStream);
        all("stream", streamed);
        Authenticator.setDefault(new Words("e", "f"));
        for (String field : new String[] {"Basic", "basic realm=x", "Basic realm=\"y\", charset=\"UTF-8\"", "Strange realm=\"z\"", "Strange a=b\r\nWWW-Authenticate: Basic realm=\"w\"", "Strange a=b, Basic realm=\"v\""}) {
            server.put("/field", "HTTP/1.1 401 No\r\nWWW-Authenticate: " + field + "\r\nContent-Length: 0\r\n\r\n", ok("in"));
            all(field, open("/field"));
        }
        Authenticator.setDefault(null);
        HttpURLConnection own = open("/own");
        own.setAuthenticator(new Words("g"));
        server.put("/own", no.replace("The place", "Own"), ok("own"));
        all("own", own);
        HttpURLConnection fresh = open("/own-post");
        fresh.setAuthenticator(new Words("i"));
        fresh.setDoOutput(true);
        fresh.setRequestProperty("Cookie", "a=b");
        write(fresh, "data");
        server.put("/own-post", no.replace("The place", "Fresh"), ok("own"));
        all("own post", fresh);
        Main.run("late", () -> fresh.setAuthenticator(new Words("j")));
        Main.run("null", () -> open("/").setAuthenticator(null));
        HttpURLConnection itself = open("/itself");
        itself.setAuthenticator(new Words("k"));
        itself.setRequestProperty("Authorization", "Basic mine");
        server.put("/itself", no.replace("The place", "Itself"), ok("own"));
        all("itself", itself);
        server.put("/stream", stream, ok("streamed"));
        HttpURLConnection alone = open("/stream");
        alone.setDoOutput(true);
        alone.setChunkedStreamingMode(0);
        write(alone, "data");
        show("stream without", alone::getInputStream);
        server.log();
        Words keeper = new Words("l", "m");
        for (String path : new String[] {"/a/b/c", "/a/b/d?/x/y", "/a/e", "/a", "/f/g", "/f/"}) {
            server.put(path, no.replace("The place", "Known"), ok("known"));
            HttpURLConnection known = open(path);
            known.setAuthenticator(keeper);
            all("known " + path, known);
        }
        String digest = "HTTP/1.1 401 No\r\nWWW-Authenticate: Digest realm=\"D\", nonce=\"abc\", qop=\"auth\", opaque=\"o\", algorithm=MD5\r\nWWW-Authenticate: Basic realm=\"B\"\r\nContent-Length: 0\r\n\r\n";
        server.put("/digest", digest, ok("digested"));
        Words digester = new Words("D", "E");
        for (int i = 0; i < 2; i++) {
            HttpURLConnection digested = open("/digest");
            digested.setAuthenticator(digester);
            all("digest", digested);
        }
        server.put("/digest/old", digest.replace("qop=\"auth\", ", "").replace(", algorithm=MD5", ""), ok("digested"));
        HttpURLConnection digested = open("/digest/old?a=b");
        server.put("/digest/old?a=b", digest.replace("qop=\"auth\", ", "").replace(", algorithm=MD5", "").replace("\"D", "\"E"), ok("digested"));
        digested.setAuthenticator(digester);
        all("digest", digested);
        Authenticator.setDefault(new Words("h"));
        server.put("http://far.example/p", "HTTP/1.1 407 No\r\nProxy-Authenticate: Basic realm=\"Proxy\"\r\nContent-Length: 0\r\n\r\n", ok("through"));
        HttpURLConnection through = (HttpURLConnection) new URL("http://far.example/p").openConnection(new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", server.port)));
        all("through", through);
        HttpURLConnection again = (HttpURLConnection) new URL("http://far.example/p").openConnection(new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", server.port)));
        all("again", again);
        PasswordAuthentication words = new PasswordAuthentication("a", new char[] {'b'});
        System.out.println(words.getUserName() + words.getPassword().length);
        show("null", () -> new PasswordAuthentication("a", null));
        show("direct", () -> Authenticator.requestPasswordAuthentication(null, 1, "p", "q", "s"));
    }
}
