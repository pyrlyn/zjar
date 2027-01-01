package com.example;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpRetryException;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** HttpURLConnection with a server in the same program. */
public final class Main {
    interface Work {
        Object run() throws Exception;
    }

    interface Act {
        void run() throws Exception;
    }

    static Server server;

    static void show(String what, Work work) {
        String result;
        try {
            result = String.valueOf(work.run());
        } catch (Exception e) {
            result = problem(e);
        }
        System.out.println(what + ": " + server.clean(result).replace("\r\n", "\\r\\n"));
    }

    private static String problem(Throwable e) {
        String text = e.toString();
        if (e instanceof HttpRetryException) text += " " + ((HttpRetryException) e).responseCode() + " " + ((HttpRetryException) e).getLocation();
        return e.getCause() == null || e.getCause() == e ? text : text + " from " + problem(e.getCause());
    }

    static void run(String what, Act act) {
        show(what, () -> {
            act.run();
            return "done";
        });
    }

    static HttpURLConnection open(String path) throws IOException {
        return (HttpURLConnection) new URL(server.at(path)).openConnection();
    }

    static String text(InputStream in) throws IOException {
        if (in == null) return "null";
        try (in) {
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
    }

    static Map<String, List<String>> sorted(Map<String, List<String>> all) {
        Map<String, List<String>> sorted = new TreeMap<>((a, b) -> a == null ? b == null ? 0 : -1 : b == null ? 1 : a.compareTo(b));
        sorted.putAll(all);
        return sorted;
    }

    /** All that a connection says. */
    static void all(String what, HttpURLConnection one) {
        System.out.println("== " + what);
        show("code", one::getResponseCode);
        show("message", one::getResponseMessage);
        show("input", () -> text(one.getInputStream()));
        show("error", () -> text(one.getErrorStream()));
        show("fields", () -> sorted(one.getHeaderFields()));
        show("order", () -> {
            StringBuilder order = new StringBuilder();
            for (int i = 0; one.getHeaderField(i) != null; i++) order.append(one.getHeaderFieldKey(i)).append('=').append(one.getHeaderField(i)).append(';');
            return order;
        });
        show("length", one::getContentLengthLong);
        show("type", one::getContentType);
        show("url", one::getURL);
        show("method", one::getRequestMethod);
        show("proxy", one::usingProxy);
        System.out.println(server.log());
    }

    static void write(HttpURLConnection one, String text) throws IOException {
        try (OutputStream out = one.getOutputStream()) {
            out.write(text.getBytes(StandardCharsets.ISO_8859_1));
        }
    }

    static String ok(String body, String... fields) {
        StringBuilder all = new StringBuilder("HTTP/1.1 200 OK\r\n");
        for (String field : fields) all.append(field).append("\r\n");
        return all + "Content-Length: " + body.length() + "\r\n\r\n" + body;
    }

    private static void answers() throws IOException {
        server.put("/", ok("hello", "Content-Type: text/plain", "X-Two: a", "x-two: b", "X-Empty:", "X-Space:   c  "));
        all("simple", open("/"));
        server.put("/a?b=c%20d&e", ok("query"));
        all("query", (HttpURLConnection) new URL(server.at("/a?b=c%20d&e#part")).openConnection());
        server.put("", ok("no path"));
        all("no path", (HttpURLConnection) new URL("http://127.0.0.1:" + server.port).openConnection());
        server.put("/?x", ok("only a query"));
        all("only a query", (HttpURLConnection) new URL("http://127.0.0.1:" + server.port + "?x").openConnection());
        all("not found", open("/missing"));
        for (int code : new int[] {201, 204, 206, 304, 305, 400, 401, 403, 407, 410, 411, 500, 503, 600}) {
            server.put("/code", "!HTTP/1.1 " + code + " Some words\r\nContent-Type: text/plain\r\n" + (code == 204 || code == 304 ? "\r\n" : "Content-Length: 4\r\n\r\nbody"));
            all("code " + code, open("/code"));
        }
        for (String start : new String[] {"HTTP/1.0 200 OK", "HTTP/1.1 200", "HTTP/1.1 200 ", "HTTP/1.1 abc", "HTTP/1.1  200 OK", "HTTP/2.0 200 OK", "ICY 200 OK", "nonsense", ""}) {
            server.put("/start", "!" + start + "\r\nA: b\r\n\r\nuntil the end");
            all("start " + start, open("/start"));
        }
        server.put("/chunks", "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n6;name=x\r\n world\r\n0\r\nAfter: all\r\n\r\n");
        all("chunks", open("/chunks"));
        server.put("/bad-chunks", "!HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\nzz\r\nhello\r\n0\r\n\r\n");
        all("bad chunks", open("/bad-chunks"));
        server.put("/short-chunks", "!HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n10\r\nhello");
        all("short chunks", open("/short-chunks"));
        server.put("/short", "!HTTP/1.1 200 OK\r\nContent-Length: 10\r\n\r\nhello");
        all("short", open("/short"));
        server.put("/fields", ok("x", "A: 1", " folded", "\tmore", "B", "C : 2", ": 3", "Date: Tue, 15 Nov 1994 08:12:31 GMT", "Last-Modified: Tue, 15 Nov 1994 08:12:31 GMT", "Expires: 0", "Number: 12", "Other-Date: Tue, 15 Nov 1994 08:12:31"));
        all("fields", open("/fields"));
        HttpURLConnection dates = open("/fields");
        show("dates", () -> dates.getDate() + " " + dates.getLastModified() + " " + dates.getExpiration() + " " + dates.getHeaderFieldInt("number", 3) + " " + dates.getHeaderFieldInt("a", 3) + " " + dates.getHeaderFieldDate("date", 4) + " " + dates.getHeaderFieldDate("other-date", 4) + " " + dates.getHeaderFieldDate("number", 4) + " " + dates.getHeaderFieldDate("none", 4));
        server.put("/continue", "HTTP/1.1 100 Continue\r\nX: y\r\n\r\n" + ok("after"));
        all("continue", open("/continue"));
        server.put("/nothing", "!");
        all("nothing", open("/nothing"));
        server.put("/encoded", ok("abc", "Content-Encoding: gzip"));
        show("encoding", () -> open("/encoded").getContentEncoding());
        server.log();
    }

    private static void requests() throws IOException {
        server.put("/", ok("fine"));
        for (String method : new String[] {"GET", "POST", "HEAD", "OPTIONS", "PUT", "DELETE", "TRACE", "PATCH", "get", "", null, "CONNECT"}) {
            HttpURLConnection one = open("/");
            run("method " + method, () -> one.setRequestMethod(method));
            all("method " + method, one);
        }
        for (String method : new String[] {null, "POST", "PUT", "DELETE", "GET", "HEAD", "OPTIONS", "TRACE"}) {
            HttpURLConnection one = open("/");
            one.setDoOutput(true);
            if (method != null) one.setRequestMethod(method);
            run("write with " + method, () -> write(one, "a=b&c=d"));
            all("wrote with " + method, one);
        }
        HttpURLConnection fixed = open("/");
        fixed.setDoOutput(true);
        fixed.setFixedLengthStreamingMode(4);
        run("fixed", () -> write(fixed, "four"));
        all("fixed", fixed);
        HttpURLConnection less = open("/");
        less.setDoOutput(true);
        less.setFixedLengthStreamingMode(4L);
        run("fixed less", () -> write(less, "fou"));
        show("fixed less", less::getResponseCode);
        HttpURLConnection more = open("/");
        more.setDoOutput(true);
        more.setFixedLengthStreamingMode(4L);
        run("fixed more", () -> write(more, "fours"));
        show("fixed more", more::getResponseCode);
        server.log();
        HttpURLConnection chunked = open("/");
        chunked.setDoOutput(true);
        chunked.setChunkedStreamingMode(16);
        run("chunked", () -> {
            try (OutputStream out = chunked.getOutputStream()) {
                for (int i = 0; i < 10; i++) out.write(("part " + i + ",").getBytes());
                out.flush();
                out.write('.');
                out.write(new byte[30]);
            }
        });
        all("chunked", chunked);
        HttpURLConnection big = open("/");
        big.setDoOutput(true);
        big.setChunkedStreamingMode(0);
        run("chunked big", () -> write(big, "x".repeat(10000)));
        all("chunked big", big);
        run("both", () -> {
            HttpURLConnection one = open("/");
            one.setChunkedStreamingMode(5);
            one.setFixedLengthStreamingMode(5);
        });
        run("both again", () -> {
            HttpURLConnection one = open("/");
            one.setFixedLengthStreamingMode(5);
            one.setChunkedStreamingMode(5);
        });
        run("negative", () -> open("/").setFixedLengthStreamingMode(-1));
        HttpURLConnection fields = open("/");
        for (String name : new String[] {"X", "x", "Host", "Connection", "Content-Length", "Origin", "Expect", "User-Agent", "Accept", "Cookie", "Authorization", "Transfer-Encoding", "Upgrade", "Via", "Keep-Alive", "Trailer", "Content-Transfer-Encoding", "Access-Control-Request-Method", "Sec-Test", "Referer", "Content-Type", "Date", "TE"}) {
            run("set " + name, () -> fields.setRequestProperty(name, "v"));
            show("get " + name, () -> fields.getRequestProperty(name));
        }
        fields.addRequestProperty("X", "w");
        show("properties", () -> sorted(fields.getRequestProperties()));
        all("fields", fields);
        run("late", () -> fields.setRequestProperty("a", "b"));
        run("late add", () -> fields.addRequestProperty("a", "b"));
        show("late get", () -> fields.getRequestProperty("a"));
        show("late get", () -> fields.getRequestProperty("X") + fields.getRequestProperty("Cookie") + fields.getRequestProperty("Authorization") + fields.getRequestProperty("Host"));
        show("late all", fields::getRequestProperties);
        run("late method", () -> fields.setRequestMethod("PUT"));
        run("late fixed", () -> fields.setFixedLengthStreamingMode(1));
        run("late chunked", () -> fields.setChunkedStreamingMode(1));
        run("late follow", () -> fields.setInstanceFollowRedirects(false));
        run("late output", () -> fields.setDoOutput(true));
        run("late input", () -> fields.setDoInput(false));
        run("bad name", () -> open("/").setRequestProperty("a:b", "c"));
        run("bad name", () -> open("/").setRequestProperty("a\nb", "c"));
        run("empty name", () -> open("/").setRequestProperty("", "c"));
        run("bad value", () -> open("/").setRequestProperty("a", "b\nc"));
        run("folded value", () -> open("/").setRequestProperty("a", "b\n c"));
        run("null value", () -> open("/").setRequestProperty("a", null));
        HttpURLConnection close = open("/");
        close.setRequestProperty("Connection", "close");
        all("close", close);
        HttpURLConnection since = open("/");
        since.setIfModifiedSince(784887151000L);
        since.setUseCaches(false);
        all("since", since);
        run("write without output", () -> open("/").getOutputStream());
        HttpURLConnection noInput = open("/");
        noInput.setDoInput(false);
        run("read without input", noInput::getInputStream);
        HttpURLConnection read = open("/");
        read.setDoOutput(true);
        read.getInputStream();
        run("write after reading", read::getOutputStream);
        HttpURLConnection twice = open("/");
        twice.setDoOutput(true);
        show("same output", () -> twice.getOutputStream() == twice.getOutputStream());
        show("same input", () -> twice.getInputStream() == twice.getInputStream());
        run("write late", () -> twice.getOutputStream().write(1));
        server.log();
        run("spaces", () -> new URL("http://127.0.0.1:" + server.port + "/a b\nc").openConnection().getInputStream());
        server.log();
        show("string", () -> open("/x"));
        show("class", () -> open("/").getClass().getName());
        show("user", () -> {
            server.put("/u", ok("user"));
            return text(new URL("http://name:word@127.0.0.1:" + server.port + "/u").openConnection().getInputStream());
        });
        System.out.println(server.log());
    }

    private static void redirects() throws IOException {
        server.put("/end", ok("the end"));
        for (int code : new int[] {300, 301, 302, 303, 304, 306, 307, 308}) {
            server.put("/go", "HTTP/1.1 " + code + " Go\r\nLocation: /end\r\nContent-Length: 2\r\n\r\ngo");
            all("go " + code, open("/go"));
            HttpURLConnection post = open("/go");
            post.setDoOutput(true);
            post.setRequestProperty("X", "y");
            write(post, "data");
            all("post " + code, post);
        }
        for (String place : new String[] {"end", "?q", "#f", "", "http://127.0.0.1:" + server.port + "/end", "https://127.0.0.1/end", "ftp://127.0.0.1/", "mine:x", "//127.0.0.1:" + server.port + "/end", "/a b"}) {
            server.put("/go", "HTTP/1.1 302 Go\r\nLocation: " + place + "\r\nContent-Length: 2\r\n\r\ngo", ok("again"));
            all("to " + server.clean(place), open("/go"));
        }
        server.put("/go", "HTTP/1.1 302 Go\r\nContent-Length: 2\r\n\r\ngo");
        all("to nowhere", open("/go"));
        server.put("/go", "HTTP/1.1 302 Go\r\nLocation: /go\r\nContent-Length: 2\r\n\r\ngo");
        HttpURLConnection endless = open("/go");
        show("endless", endless::getResponseCode);
        show("endless", () -> text(endless.getInputStream()));
        show("asked", () -> server.log().split("GET").length);
        HttpURLConnection stay = open("/go");
        stay.setInstanceFollowRedirects(false);
        all("stay", stay);
        show("follows", () -> HttpURLConnection.getFollowRedirects() + " " + stay.getInstanceFollowRedirects());
        HttpURLConnection.setFollowRedirects(false);
        all("stay all", open("/go"));
        HttpURLConnection.setFollowRedirects(true);
        for (int i = 0; i < 2; i++) {
            HttpURLConnection stream = open("/go");
            stream.setDoOutput(true);
            if (i == 0) stream.setFixedLengthStreamingMode(4);
            else stream.setChunkedStreamingMode(100);
            write(stream, "data");
            show("stream", stream::getInputStream);
            all("stream", stream);
        }
        server.put("/go", "HTTP/1.1 302 Go\r\nLocation: /end\r\nContent-Length: 2\r\n\r\ngo");
        server.put("/see", "HTTP/1.1 303 Go\r\nLocation: /end\r\nContent-Length: 2\r\n\r\ngo");
        for (String path : new String[] {"/go", "/see"}) {
            for (String method : new String[] {"PUT", "DELETE", "OPTIONS", "HEAD"}) {
                HttpURLConnection one = open(path);
                one.setRequestMethod(method);
                one.setRequestProperty("X", "y");
                if (method.equals("PUT")) {
                    one.setDoOutput(true);
                    write(one, "data");
                }
                all(path + " " + method, one);
            }
        }
        server.put("/p307", "HTTP/1.1 307 Go\r\nLocation: /end\r\nContent-Length: 0\r\n\r\n");
        HttpURLConnection head = open("/p307");
        head.setRequestMethod("HEAD");
        all("head", head);
    }

    private static void life() throws Exception {
        server.put("/", ok("fine"));
        for (int i = 0; i < 3; i++) text(open("/").getInputStream());
        System.out.println(server.log());
        open("/").getInputStream();
        text(open("/").getInputStream());
        System.out.println(server.log());
        HttpURLConnection one = open("/");
        run("disconnect early", one::disconnect);
        show("then", () -> text(one.getInputStream()));
        one.disconnect();
        show("after disconnect", one::getResponseCode);
        show("after disconnect", () -> text(one.getInputStream()));
        text(open("/").getInputStream());
        System.out.println(server.log());
        server.put("/close", ok("closes", "Connection: close"));
        text(open("/close").getInputStream());
        text(open("/").getInputStream());
        System.out.println(server.log());
        server.put("/old", "HTTP/1.0 200 OK\r\nConnection: keep-alive\r\nContent-Length: 3\r\n\r\nold");
        text(open("/old").getInputStream());
        text(open("/").getInputStream());
        System.out.println(server.log());
        // Kept, but gone when it is asked again.
        server.put("/gone", "!" + ok("gone"));
        text(open("/gone").getInputStream());
        Thread.sleep(50);
        show("again", () -> text(open("/").getInputStream()));
        System.out.println(server.log());
        text(open("/").getInputStream());
        server.put("/once", "!", ok("second try"));
        show("once", () -> text(open("/once").getInputStream()));
        System.out.println(server.log());
        text(open("/").getInputStream());
        server.put("/once", "!", ok("second try"));
        HttpURLConnection post = open("/once");
        post.setDoOutput(true);
        write(post, "data");
        show("once with data", () -> text(post.getInputStream()));
        System.out.println(server.log());
        server.put("/slow", "~" + ok("slow"));
        HttpURLConnection slow = open("/slow");
        slow.setReadTimeout(50);
        show("slow", slow::getInputStream);
        show("slow again", slow::getInputStream);
        show("slow code", slow::getResponseCode);
        server.log();
        server.put("/slow-body", "HTTP/1.1 200 OK\r\nContent-Length: 10\r\n\r\nhello");
        HttpURLConnection body = open("/slow-body");
        body.setReadTimeout(50);
        InputStream in = body.getInputStream();
        show("part", () -> new String(in.readNBytes(5)));
        show("rest", in::read);
        body.disconnect();
        server.log();
        int free;
        try (java.net.ServerSocket other = new java.net.ServerSocket(0)) {
            free = other.getLocalPort();
        }
        HttpURLConnection refused = (HttpURLConnection) new URL("http://127.0.0.1:" + free + "/").openConnection();
        show("refused", refused::getResponseCode);
        show("refused again", refused::getInputStream);
        show("refused message", refused::getResponseMessage);
        show("refused field", () -> refused.getHeaderField("a") + refused.getHeaderField(0) + refused.getHeaderFieldKey(0) + refused.getHeaderFields() + refused.getErrorStream());
        run("refused connect", refused::connect);
        show("unknown", () -> new URL("http://no-such-name.invalid/").openConnection().getInputStream());
        show("no host", () -> new URL("http:///x").openConnection().getInputStream());
        HttpURLConnection connected = open("/");
        run("connect", connected::connect);
        run("connect again", connected::connect);
        run("connected property", () -> connected.setRequestProperty("a", "b"));
        run("connected method", () -> connected.setRequestMethod("HEAD"));
        show("connected", () -> text(connected.getInputStream()));
        System.out.println(server.log());
        HttpURLConnection direct = (HttpURLConnection) new URL(server.at("/")).openConnection(Proxy.NO_PROXY);
        all("no proxy", direct);
        run("null proxy", () -> new URL(server.at("/")).openConnection(null));
        show("stream", () -> text(new URL(server.at("/")).openStream()));
        InputStream some = open("/").getInputStream();
        show("available", some::available);
        show("skip", () -> some.skip(2));
        show("read", () -> (char) some.read());
        show("mark", () -> {
            if (!some.markSupported()) return "no";
            some.mark(10);
            int first = some.read();
            some.reset();
            return first == some.read();
        });
        show("end", some::read);
        some.close();
        show("closed", some::read);
        show("closed available", some::available);
        // What is left of an answer is read or not, so the connection is another one or not.
        server.log();
        server.numbers = false;
        server.put("/large", ok("0123456789".repeat(50000)));
        show("large", () -> text(open("/large").getInputStream()).length());
        InputStream left = open("/large").getInputStream();
        left.read();
        left.close();
        show("after some of it", () -> text(open("/").getInputStream()));
        System.out.println(server.log());
        URLConnection content = open("/");
        show("content length", content::getContentLength);
        show("still", () -> text(content.getInputStream()));
        Expecting.run(server);
    }

    /** What a server says about a body before it comes. */
    private static final class Expecting {
        static void run(Server server) throws IOException {
            String[] all = {"?HTTP/1.1 100 Continue\r\n\r\n?" + ok("taken"), "?HTTP/1.1 417 No\r\nContent-Length: 2\r\n\r\nno?!"};
            for (String answer : all) {
                server.put("/expect", answer);
                HttpURLConnection one = open("/expect");
                one.setDoOutput(true);
                one.setRequestProperty("Expect", "100-continue");
                one.setFixedLengthStreamingMode(4);
                Main.run("expect", () -> write(one, "data"));
                all("expect", one);
            }
        }
    }

    public static void main(String[] args) throws Exception {
        try (Server one = new Server()) {
            server = one;
            for (String part : args.length > 0 ? args : new String[] {"answers", "requests", "redirects", "details", "proxies", "refused", "life"}) {
                System.out.println("==== " + part);
                switch (part) {
                    case "answers" -> answers();
                    case "requests" -> requests();
                    case "redirects" -> redirects();
                    case "details" -> Details.run(server);
                    case "proxies" -> Proxies.run(server);
                    case "refused" -> Refused.run(server);
                    default -> {
                        try (Server other = new Server()) {
                            server = other;
                            server.numbers = true;
                            life();
                        }
                    }
                }
            }
        }
    }
}
