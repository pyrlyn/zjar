package com.example;

import static com.example.Main.all;
import static com.example.Main.ok;
import static com.example.Main.open;
import static com.example.Main.show;
import static com.example.Main.write;

import java.net.Authenticator;
import java.net.HttpURLConnection;
import java.net.PasswordAuthentication;

/** Words that a server took or not, another proxy, and what is remembered of a failure. */
final class Refused {
    private Refused() {}

    private static int asked;

    static void run(Server server) throws Exception {
        Authenticator.setDefault(new Authenticator() {
            protected PasswordAuthentication getPasswordAuthentication() {
                asked++;
                return new PasswordAuthentication("me", getRequestingPrompt().toCharArray());
            }
        });
        try {
            digests(server);
            endless(server);
        } finally {
            Authenticator.setDefault(null);
        }
        others(server);
        failures(server);
    }

    private static String no(int code, String words) {
        return "HTTP/1.1 " + code + " No\r\n" + (code == 407 ? "Proxy" : "WWW") + "-Authenticate: " + words + "\r\nContent-Length: 0\r\n\r\n";
    }

    private static void ask(String path) throws Exception {
        asked = 0;
        all(path, open(path));
        System.out.println("asked " + asked);
    }

    /** Which paths get the words of another one without a question. */
    private static void digests(Server server) throws Exception {
        String[] paths = {"/d/a", "/d/a", "/d/a/b", "/d/ab", "/d/b", "/d/", "/e/x"};
        String[] all = {"Digest realm=\"one\", nonce=\"n\"", "Digest realm=\"two\", nonce=\"n\", qop=\"auth\", domain=\"/e /d/b\"", "Digest realm=\"three\", nonce=\"n\", domain=\"/f\"", "Basic realm=\"four\""};
        for (int i = 0; i < all.length; i++) {
            for (String path : paths) {
                server.put("/" + i + path, no(401, all[i].replace("\"/", "\"/" + i + "/").replace(" /", " /" + i + "/")), ok("in"));
                ask("/" + i + path);
            }
        }
        // It took them, and now it does not.
        server.put("/0/d/a", no(401, all[0].replace("n\"", "m\"")), ok("in"));
        ask("/0/d/a");
        server.put("/0/d/a", no(401, all[0].replace("n\"", "o\", stale=true")), ok("in"));
        ask("/0/d/a");
    }

    /** The last refusal is what the program sees. */
    private static void endless(Server server) throws Exception {
        for (String words : new String[] {"Basic realm=\"never\"", "Digest realm=\"never\", nonce=\"n\", qop=\"auth\""}) {
            server.put("/never", no(401, words));
            asked = 0;
            HttpURLConnection never = open("/never");
            show("never", never::getResponseCode);
            show("never", never::getInputStream);
            System.out.println("asked " + asked + " " + server.log().split("GET /never").length);
        }
    }

    /** A server that names a proxy for its address. */
    private static void others(Server server) throws Exception {
        try (Server proxy = new Server()) {
            server.put("/305", "HTTP/1.1 305 Use\r\nLocation: http://127.0.0.1:" + proxy.port + "/z\r\nContent-Length: 0\r\n\r\n");
            proxy.put(server.at("/305"), ok("from the proxy"));
            for (boolean post : new boolean[] {false, true}) {
                HttpURLConnection through = open("/305");
                if (post) {
                    through.setDoOutput(true);
                    write(through, "data");
                }
                all("305", through);
                System.out.println(through.usingProxy() + " " + server.clean(proxy.log()));
            }
            HttpURLConnection stays = open("/305");
            stays.setInstanceFollowRedirects(false);
            show("305 stays", stays::getResponseCode);
            show("305 stays", () -> stays.getHeaderFields().size());
        }
        server.put("/305", "HTTP/1.1 305 Use\r\nLocation: http://127.0.0.1:1/\r\nContent-Length: 0\r\n\r\n");
        HttpURLConnection nobody = open("/305");
        all("305 to nobody", nobody);
        System.out.println(nobody.usingProxy());
    }

    private static void twice(String what, HttpURLConnection one) {
        for (int i = 0; i < 3; i++) show(what, () -> one.getInputStream() != null);
        try {
            one.getInputStream();
        } catch (Exception e) {
            for (Throwable t = e.getCause(); t != null; t = t.getCause()) System.out.println("  by " + t);
        }
        show(what, one::getResponseCode);
        show(what, () -> one.getHeaderFields().size());
    }

    private static void failures(Server server) throws Exception {
        for (String answer : new String[] {"", "HTTP", "HTTP/1.", "HTTP/1.1", "HTTP/1.1 200 O", "garbage!", "HTTP/1.1 200 OK\r\nA: b", "HTTP/1.1 100 Go\r\n\r\n"}) {
            server.put("/short", "!" + answer);
            twice("[" + answer.trim() + "]", open("/short"));
        }
        server.log();
        server.put("/length", ok("fine"));
        HttpURLConnection little = open("/length");
        little.setDoOutput(true);
        little.setFixedLengthStreamingMode(3);
        twice("too little", little);
        HttpURLConnection none = open("/length");
        none.setFixedLengthStreamingMode(3);
        twice("no output", none);
        HttpURLConnection empty = open("/length");
        empty.setDoOutput(true);
        empty.setChunkedStreamingMode(9);
        server.log();
        all("only the answer", empty);
    }
}
