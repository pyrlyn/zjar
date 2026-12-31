package com.example;

import java.net.Authenticator;
import java.net.CookieManager;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.Optional;

/** Redirects, passwords, cookies, proxies and time limits. */
final class Follow {
    private Follow() {}

    private static HttpClient.Builder one() {
        return HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1);
    }

    private static String moved(int code, String to) {
        return "HTTP/1.1 " + code + " Moved\r\n" + (to == null ? "" : "Location: " + to + "\r\n") + "Content-Length: 4\r\n\r\ngone";
    }

    private static void all(String what, HttpClient client, HttpRequest request) {
        System.out.println("== " + what);
        Main.show("answer", () -> {
            HttpResponse<String> answer = client.send(request, BodyHandlers.ofString());
            StringBuilder text = new StringBuilder(Main.text(answer));
            for (Optional<HttpResponse<String>> before = answer.previousResponse(); before.isPresent(); before = before.get().previousResponse()) text.append("\n  before: ").append(Main.text(before.get())).append(' ').append(before.get().request().headers());
            return text;
        });
        System.out.println(Main.server.log());
    }

    static void run() {
        redirects();
        passwords();
        cookies();
        proxies();
        times();
    }

    private static void redirects() {
        Server server = Main.server;
        server.put("/end", Main.ok("end"));
        HttpClient normal = one().followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpClient always = one().followRedirects(HttpClient.Redirect.ALWAYS).build();
        for (int code : new int[] {300, 301, 302, 303, 304, 305, 307, 308}) {
            server.put("/from", moved(code, "/end").replace(code == 304 ? "\r\n\r\ngone" : "none", "\r\n\r\n").replace(code == 304 ? "Content-Length: 4" : "none", "X: y"));
            all("redirect " + code, normal, Main.to("/from").header("A", "b").build());
            all("redirect of POST " + code, normal, Main.to("/from").POST(BodyPublishers.ofString("data")).build());
        }
        all("never", Main.client, Main.to("/from").build());
        for (String place : new String[] {"end", "?q", "#f", server.at("/end"), "http://localhost:" + server.port + "/end", "https://127.0.0.1:1/", "ftp://127.0.0.1/", "mine:x", null}) {
            server.put("/from", moved(302, place));
            all("to " + (place == null ? null : server.clean(place)), normal, Main.to("/from").build());
        }
        server.put("/from", moved(302, "/from"));
        all("around", always, Main.to("/from").build());
        server.put("/from", moved(302, "http://localhost:" + server.port + "/end"));
        all("to another host", normal, Main.to("/from").header("Authorization", "mine").header("Cookie", "a=b").build());
        server.put("/from", moved(302, "ftp://127.0.0.1/"));
        all("always to ftp", always, Main.to("/from").build());
        server.put("/from", moved(303, "/end"));
        all("PUT to 303", normal, Main.to("/from").PUT(BodyPublishers.ofString("data")).build());
        server.put("/from", moved(302, "/end"));
        all("put", normal, Main.to("/from").PUT(BodyPublishers.ofString("data")).build());
    }

    /** Knows the realms `one`, `two` and `no`. */
    private static final class Asked extends Authenticator {
        @Override
        protected PasswordAuthentication getPasswordAuthentication() {
            System.out.println("  asked: " + Main.server.clean(getRequestingHost() + " " + getRequestingSite() + " " + getRequestingPort() + " " + getRequestingProtocol() + " " + getRequestingPrompt() + " " + getRequestingScheme() + " " + getRequestingURL() + " " + getRequestorType()));
            return getRequestingPrompt().equals("null") ? null : new PasswordAuthentication("user", getRequestingPrompt().toCharArray());
        }
    }

    private static String refused(String scheme) {
        return "HTTP/1.1 401 No\r\nWWW-Authenticate: " + scheme + "\r\nContent-Length: 2\r\n\r\nno";
    }

    private static void passwords() {
        Server server = Main.server;
        HttpClient client = one().authenticator(new Asked()).build();
        server.put("/in/a", refused("Basic realm=\"one\""), Main.ok("in"));
        all("password", client, Main.to("/in/a").build());
        server.put("/in/b", Main.ok("in"));
        all("the same directory", client, Main.to("/in/b").build());
        server.put("/other", Main.ok("in"));
        all("another directory", client, Main.to("/other").build());
        server.put("/wrong/a", refused("Basic realm=\"two\""));
        all("wrong", client, Main.to("/wrong/a").build());
        server.put("/null", refused("Basic realm=\"null\""));
        all("no password", client, Main.to("/null").build());
        for (String scheme : new String[] {"Digest realm=\"one\", nonce=\"abc\"", "Basic", "Other realm=\"one\"", "basic realm=\"one\"", "Basic realm=one"}) {
            server.put("/scheme/a", refused(scheme), Main.ok("in"));
            all("scheme " + scheme, client, Main.to("/scheme/a").build());
        }
        server.put("/none", "HTTP/1.1 401 No\r\nContent-Length: 2\r\n\r\nno");
        all("no scheme", client, Main.to("/none").build());
        server.put("/post/a", refused("Basic realm=\"one\""), Main.ok("in"));
        all("password for POST", client, Main.to("/post/a").POST(BodyPublishers.ofString("data")).build());
        server.put("/own/a", refused("Basic realm=\"one\""), Main.ok("in"));
        all("own field", client, Main.to("/own/a").header("Authorization", "mine").build());
    }

    private static void cookies() {
        CookieManager cookies = new CookieManager();
        HttpClient client = one().cookieHandler(cookies).followRedirects(HttpClient.Redirect.NORMAL).build();
        Main.server.put("/set", Main.ok("set", "Set-Cookie: a=b; Path=/", "Set-Cookie: c=d; Path=/deep"));
        all("set cookies", client, Main.to("/set").build());
        Main.server.put("/deep/get", Main.ok("get"));
        all("send cookies", client, Main.to("/deep/get").build());
        all("with own", client, Main.to("/deep/get").header("Cookie", "e=f").build());
        System.out.println(cookies.getCookieStore().getCookies());
    }

    private static void proxies() {
        ProxySelector there = ProxySelector.of(new InetSocketAddress("127.0.0.1", Main.server.port));
        HttpClient client = one().proxy(there).authenticator(new Asked()).build();
        Main.server.put("http://far.example/a", Main.ok("far"));
        all("proxy", client, HttpRequest.newBuilder(URI.create("http://far.example/a")).build());
        Main.server.put("http://far.example/b?c", "HTTP/1.1 407 No\r\nProxy-Authenticate: Basic realm=\"one\"\r\nContent-Length: 2\r\n\r\nno", Main.ok("far"));
        all("password of a proxy", client, HttpRequest.newBuilder(URI.create("http://far.example/b?c")).build());
        Main.server.put("far.example:443", "HTTP/1.1 403 No\r\nContent-Length: 2\r\n\r\nno");
        all("tunnel refused", client, HttpRequest.newBuilder(URI.create("https://far.example/a")).build());
        Main.server.put("far.example:444", "HTTP/1.1 407 No\r\nProxy-Authenticate: Basic realm=\"one\"\r\nContent-Length: 2\r\n\r\nno", "HTTP/1.1 502 No\r\nContent-Length: 0\r\n\r\n");
        all("tunnel with a password", client, HttpRequest.newBuilder(URI.create("https://far.example:444/a")).build());
        all("no proxy", one().proxy(HttpClient.Builder.NO_PROXY).build(), Main.to("/end").build());
    }

    private static void times() {
        Main.server.put("/slow", "~" + Main.ok("slow"));
        all("time", Main.client, Main.to("/slow").timeout(Duration.ofMillis(100)).build());
        all("enough time", Main.client, Main.to("/slow").build());
        Main.show("no connection", () -> one().connectTimeout(Duration.ofMillis(200)).build().send(HttpRequest.newBuilder(URI.create("http://10.255.255.1/")).build(), BodyHandlers.discarding()));
        Main.show("no connection, time of the request", () -> Main.client.send(HttpRequest.newBuilder(URI.create("http://10.255.255.1/")).timeout(Duration.ofMillis(200)).build(), BodyHandlers.discarding()));
        Main.show("interrupt", () -> {
            Thread.currentThread().interrupt();
            return Main.client.send(Main.to("/slow").build(), BodyHandlers.ofString());
        });
        System.out.println(Thread.interrupted());
        Main.server.log();
    }
}
