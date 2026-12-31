package com.example;

import java.net.CookieManager;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** What the builders take. */
final class Builders {
    private Builders() {}

    private static String text(HttpRequest one) {
        return one + " " + one.method() + " " + one.uri() + " " + one.headers() + " " + one.timeout() + " " + one.version() + " " + one.expectContinue() + " " + one.bodyPublisher().map(HttpRequest.BodyPublisher::contentLength);
    }

    private static String text(HttpClient one) {
        return one.cookieHandler().isPresent() + " " + one.connectTimeout() + " " + one.followRedirects() + " " + one.proxy().isPresent() + " " + one.authenticator() + " " + one.version() + " " + one.executor().isPresent();
    }

    static void run() {
        System.out.println("== clients");
        Main.show("new", () -> text(HttpClient.newHttpClient()));
        Main.show("class", () -> HttpClient.newHttpClient().getClass() + " " + HttpClient.newHttpClient().toString().replaceAll("@.*", ""));
        Main.show("protocols", () -> Arrays.toString(HttpClient.newHttpClient().sslParameters().getProtocols()));
        Main.show("all", () -> text(HttpClient.newBuilder().cookieHandler(new CookieManager()).connectTimeout(Duration.ofSeconds(2)).followRedirects(HttpClient.Redirect.NORMAL).proxy(ProxySelector.of(null)).version(HttpClient.Version.HTTP_1_1).executor(Runnable::run).priority(3).build()));
        Main.show("priority 0", () -> HttpClient.newBuilder().priority(0));
        Main.show("priority 256", () -> text(HttpClient.newBuilder().priority(256).build()));
        Main.show("priority 257", () -> HttpClient.newBuilder().priority(257));
        Main.show("no time", () -> HttpClient.newBuilder().connectTimeout(Duration.ZERO));
        Main.show("less than no time", () -> HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(-1)));
        Main.show("null time", () -> HttpClient.newBuilder().connectTimeout(null));
        Main.show("null cookies", () -> HttpClient.newBuilder().cookieHandler(null));
        Main.show("null version", () -> HttpClient.newBuilder().version(null));
        Main.show("null redirects", () -> HttpClient.newBuilder().followRedirects(null));
        Main.show("null proxy", () -> HttpClient.newBuilder().proxy(null));
        Main.show("null executor", () -> HttpClient.newBuilder().executor(null));
        Main.show("null authenticator", () -> HttpClient.newBuilder().authenticator(null));
        Main.show("versions", () -> Arrays.toString(HttpClient.Version.values()) + Arrays.toString(HttpClient.Redirect.values()));

        System.out.println("== requests");
        URI place = URI.create("http://a/b");
        Main.show("least", () -> text(HttpRequest.newBuilder(place).build()));
        Main.show("no address", () -> HttpRequest.newBuilder().build());
        Main.show("null address", () -> HttpRequest.newBuilder((URI) null));
        for (String other : new String[] {"ftp://a/", "/a", "http:a", "HTTP://A/", "https://a", "http:///a", "http://a_b/", "http://a:b/", "http://a:99999/", "http://u@a/"}) {
            Main.show(other, () -> text(HttpRequest.newBuilder(URI.create(other)).build()));
        }
        Main.show("all", () -> text(HttpRequest.newBuilder(place).version(HttpClient.Version.HTTP_1_1).timeout(Duration.ofMillis(5)).expectContinue(true).headers("a", "b", "c", "d").POST(BodyPublishers.ofString("abc")).build()));
        Main.show("set", () -> text(HttpRequest.newBuilder(place).header("a", "b").header("A", "c").setHeader("a", "d").build()));
        for (String name : new String[] {"", " ", "a b", "a:", "\u00e4", "Host", "content-length", "Connection", "expect", "Upgrade", "Date", "Origin", "Transfer-Encoding", "Cookie"}) {
            Main.show("field \"" + name + "\"", () -> text(HttpRequest.newBuilder(place).header(name, "x").build()));
        }
        for (String value : new String[] {"", " a", "a\tb", "a\nb", "a\rb", "\u00e4", "\u20ac", "a\0"}) {
            Main.show("value " + value.length(), () -> text(HttpRequest.newBuilder(place).header("a", value).build()).replace('\0', '0'));
        }
        Main.show("one text", () -> HttpRequest.newBuilder(place).headers("a"));
        Main.show("no texts", () -> HttpRequest.newBuilder(place).headers());
        Main.show("null name", () -> HttpRequest.newBuilder(place).header(null, "a"));
        Main.show("null value", () -> HttpRequest.newBuilder(place).header("a", null));
        Main.show("no time", () -> HttpRequest.newBuilder(place).timeout(Duration.ZERO));
        Main.show("null version", () -> HttpRequest.newBuilder(place).version(null));
        Main.show("null body", () -> HttpRequest.newBuilder(place).POST(null));
        for (String name : new String[] {"", "a b", "CONNECT", "connect", "GET", "TRACE", "x-y"}) {
            Main.show("method " + name, () -> text(HttpRequest.newBuilder(place).method(name, BodyPublishers.noBody()).build()));
        }
        HttpRequest.Builder first = HttpRequest.newBuilder(place).header("a", "b").DELETE();
        HttpRequest.Builder copy = first.copy().header("a", "c").GET();
        Main.show("first", () -> text(first.build()));
        Main.show("copy", () -> text(copy.build()));
        Main.show("same", () -> first.build().equals(HttpRequest.newBuilder(URI.create("http://a/b")).header("a", "b").DELETE().build()) + " " + first.build().equals(copy.build()) + " " + (first.build().hashCode() == HttpRequest.newBuilder(place).DELETE().header("a", "b").build().hashCode()));

        System.out.println("== fields");
        Map<String, List<String>> map = new TreeMap<>(Map.of("B", List.of("1", "2"), "a", List.of(" 5 "), "n", List.of()));
        HttpHeaders fields = HttpHeaders.of(map, (name, value) -> true);
        Main.show("text", () -> fields);
        Main.show("map", () -> fields.map() + " " + fields.map().get("b") + " " + fields.map().containsKey("A") + " " + fields.map().size());
        Main.show("first", () -> fields.firstValue("b") + " " + fields.firstValue("c") + " " + fields.firstValueAsLong("b") + " " + fields.firstValueAsLong("c") + " " + fields.allValues("B") + " " + fields.allValues("c"));
        Main.show("no number", () -> HttpHeaders.of(Map.of("a", List.of("x")), (name, value) -> true).firstValueAsLong("a"));
        Main.show("filter", () -> HttpHeaders.of(map, (name, value) -> !value.equals("1")));
        Main.show("same", () -> fields.equals(HttpHeaders.of(Map.of("b", List.of("1", "2"), "A", List.of("5")), (name, value) -> true)) + " " + (fields.hashCode() == HttpHeaders.of(Map.of("b", List.of("1", "2"), "A", List.of("5")), (name, value) -> true).hashCode()) + " " + fields.equals("a"));
        Main.show("empty name", () -> HttpHeaders.of(Map.of(" ", List.of("x")), (name, value) -> true));
        Main.show("twice", () -> HttpHeaders.of(new TreeMap<>(Map.of("a", List.of("x"), "A", List.of("y"))), (name, value) -> true));
        Main.show("change", () -> fields.map().put("c", List.of()));
        Main.show("change values", () -> fields.allValues("b").add("c"));
        Main.show("null name", () -> fields.firstValue(null));
        Main.show("exceptions", () -> new HttpTimeoutException("a") + " " + new HttpConnectTimeoutException("b") + " " + Set.of(new HttpConnectTimeoutException(null) instanceof HttpTimeoutException));
    }
}
