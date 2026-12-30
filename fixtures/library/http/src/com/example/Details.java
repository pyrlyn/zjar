package com.example;

import static com.example.Main.all;
import static com.example.Main.ok;
import static com.example.Main.open;
import static com.example.Main.show;
import static com.example.Main.sorted;
import static com.example.Main.text;
import static com.example.Main.write;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.List;
import java.util.Map;

/** What is seldom seen of a connection. */
final class Details {
    private Details() {}

    static void run(Server server) throws Exception {
        server.put("/", ok("fine"));
        for (String name : new String[] {"", " ", "a b", "a\r", "a\t", "é", "a:", ":"}) Main.run("name [" + name.replace("\r", "\\r") + "]", () -> open("/").setRequestProperty(name, "v"));
        for (String value : new String[] {"", " ", "a\r", "a\n", "a\r\n", "a\r\n b", "a\n\tb", "a\n\n b", "\n", "\n b", "a\rb", "é", "a\n b\nc"}) {
            HttpURLConnection one = open("/");
            Main.run("value", () -> one.addRequestProperty("a", value));
            show("value", () -> {
                text(one.getInputStream());
                String log = server.log();
                int at = log.indexOf("a:");
                return at < 0 ? "none" : log.substring(at, log.indexOf("User-Agent")).replace("\r", "\\r").replace("\n", "\\n");
            });
        }
        HttpURLConnection none = open("/");
        none.setRequestProperty("a", null);
        none.setRequestProperty("Connection", "Close");
        none.setRequestProperty("cache-control", "mine");
        none.setUseCaches(false);
        all("null value", none);
        HttpURLConnection keep = open("/");
        keep.setRequestProperty("X", "1");
        keep.setUseCaches(false);
        keep.setRequestProperty("If-Modified-Since", "never");
        keep.setIfModifiedSince(1000);
        all("no caches", keep);
        HttpURLConnection typed = open("/");
        typed.setDoOutput(true);
        typed.setRequestProperty("content-type", "text/plain");
        typed.setIfModifiedSince(1000);
        write(typed, "text");
        all("typed", typed);
        HttpURLConnection empty = open("/");
        empty.setDoOutput(true);
        all("no output", empty);
        HttpURLConnection opened = open("/");
        opened.setDoOutput(true);
        OutputStream kept = opened.getOutputStream();
        kept.write('x');
        show("before the end", () -> text(opened.getInputStream()));
        Main.run("after the answer", () -> kept.write('y'));
        Main.run("after the answer", kept::flush);
        Main.run("after the answer", kept::close);
        System.out.println(server.log());
        HttpURLConnection closed = open("/");
        closed.setDoOutput(true);
        OutputStream shut = closed.getOutputStream();
        shut.write('x');
        shut.close();
        Main.run("closed", () -> shut.write('y'));
        Main.run("closed", shut::close);
        all("closed", closed);
        HttpURLConnection fixed = open("/");
        fixed.setDoOutput(true);
        fixed.setFixedLengthStreamingMode(0);
        OutputStream nothing = fixed.getOutputStream();
        nothing.close();
        Main.run("fixed closed", () -> nothing.write('y'));
        all("fixed 0", fixed);
        HttpURLConnection open = open("/");
        open.setDoOutput(true);
        open.setChunkedStreamingMode(0);
        OutputStream chunks = open.getOutputStream();
        chunks.write("some".getBytes());
        Main.run("not closed", open::getInputStream);
        chunks.close();
        Main.run("chunked closed", () -> chunks.write('y'));
        all("chunked", open);
        for (int size : new int[] {1, 2, 3, 5, 6, 7, 20, 21, 22, 23, 24}) {
            HttpURLConnection small = open("/");
            small.setDoOutput(true);
            small.setChunkedStreamingMode(size);
            write(small, "0123456789".repeat(5));
            small.getResponseCode();
            String log = server.log();
            System.out.println(size + log.substring(log.lastIndexOf('>')));
        }
        server.put("/bodies", ok("0123456789"));
        for (String method : new String[] {"GET", "POST"}) {
            for (int mode = 0; mode < 3; mode++) {
                server.put("/lost", "!", "!", ok("third"));
                HttpURLConnection lost = open("/lost");
                lost.setRequestMethod(method);
                if (mode > 0) {
                    lost.setDoOutput(true);
                    lost.setRequestProperty("Connection", "close");
                    if (mode == 1) lost.setFixedLengthStreamingMode(4);
                    write(lost, "data");
                }
                show("lost " + method + mode, lost::getResponseCode);
                show("asked", () -> server.log().split("/lost").length - 1);
            }
        }
        server.put("/names", ok("x", "Key With Space: v", "a:b:c", "tab\t: x", "Same: 1", "same: 2", "SAME: 3", "Set-Cookie: a=b", "Set-Cookie: c=d; HttpOnly", "Bytes: \u00e9\u00ff", " folded first", "Many:    a    b   "));
        HttpURLConnection names = open("/names");
        all("names", names);
        show("same", () -> names.getHeaderField("same") + names.getHeaderField("SAME") + names.getHeaderField((String) null) + names.getHeaderField(-1) + names.getHeaderFieldKey(0) + names.getHeaderFieldKey(-1) + names.getHeaderField(100));
        show("change", () -> names.getHeaderFields().put("a", List.of()));
        show("change", () -> names.getHeaderFields().get("a").add("x"));
        server.put("/early", "!HTTP/1.1 102 Processing\r\nA: b\r\n\r\n" + ok("late"));
        all("early", open("/early"));
        for (String field : new String[] {"Content-Length: x", "Content-Length: -5", "Content-Length: 1\r\nContent-Length: 4", "content-length:4", "Transfer-Encoding: gzip\r\nContent-Length: 4", "Transfer-Encoding: chunked\r\nContent-Length: 2", "Content-Encoding: x"}) {
            server.put("/length", "!HTTP/1.1 200 OK\r\n" + field + "\r\n\r\n" + (field.contains("chunked") ? "4\r\nbody\r\n0\r\n\r\n" : "body"));
            HttpURLConnection length = open("/length");
            show(field, () -> length.getContentLength() + " " + text(length.getInputStream()));
        }
        server.log();
        server.put("/missing", "HTTP/1.1 404 No\r\nContent-Length: 4\r\n\r\ngone");
        HttpURLConnection missing = open("/missing");
        show("missing", missing::getInputStream);
        show("missing again", missing::getInputStream);
        show("missing", () -> text(missing.getErrorStream()));
        show("missing length", missing::getContentLength);
        HttpURLConnection quiet = open("/missing");
        show("not asked", quiet::getErrorStream);
        show("length", quiet::getContentLength);
        show("then", () -> text(quiet.getErrorStream()));
        for (String bad : new String[] {"/a\rb", "/a\tb", "/a\u0001b", "/é", "/a\nb"}) {
            Main.run("place", () -> {
                HttpURLConnection one = open(bad);
                System.out.println("opened");
                one.getInputStream();
            });
        }
        server.log();
        server.put("/go", "HTTP/1.1 302 Go\r\nLocation: http://localhost:" + server.port + "/\r\nSet-Cookie: moved=1\r\nContent-Length: 0\r\n\r\n");
        server.put("/here", "HTTP/1.1 302 Go\r\nLocation: /\r\nContent-Length: 0\r\n\r\n");
        for (String path : new String[] {"/go", "/here"}) {
            HttpURLConnection far = open(path);
            far.setRequestProperty("Authorization", "Basic eA==");
            far.setRequestProperty("Cookie", "a=b");
            far.setRequestProperty("X", "y");
            all("far", far);
        }
        try (Server other = new Server()) {
            other.put("/", ok("other"));
            server.put("/port", "HTTP/1.1 302 Go\r\nLocation: " + other.at("/") + "\r\nContent-Length: 0\r\n\r\n");
            HttpURLConnection port = open("/port");
            port.setRequestProperty("Authorization", "Basic eA==");
            port.setRequestProperty("Cookie", "a=b");
            show("other port", () -> text(port.getInputStream()));
            server.log();
            System.out.println(other.log());
        }
        base();
        CookieHandler.setDefault(new Jar(server));
        try {
            server.put("/cookies", ok("sweet", "Set-Cookie: a=b", "Set-Cookie: c=d; HttpOnly", "Set-Cookie2: e=f", "Set-Cookie:"));
            HttpURLConnection sweet = open("/cookies");
            sweet.setRequestProperty("X", "y");
            all("cookies", sweet);
            HttpURLConnection own = open("/cookies");
            own.setRequestProperty("Cookie", "own=1");
            own.setDoOutput(true);
            write(own, "data");
            all("own cookies", own);
            all("moved", open("/go"));
        } finally {
            CookieHandler.setDefault(null);
        }
        InputStream both = open("/bodies").getInputStream();
        byte[] some = new byte[20];
        show("nothing", () -> both.read(some, 0, 0));
        show("some", () -> both.read(some, 2, 4) + new String(some, 0, 6).trim());
        show("skip", () -> both.skip(100));
        show("end", () -> both.read(some));
        show("end", () -> both.read(some, 0, 0));
        both.close();
        both.close();
        show("closed", () -> both.read(some));
        show("closed", () -> both.skip(1));
        show("constants", () -> HttpURLConnection.HTTP_OK + HttpURLConnection.HTTP_VERSION + HttpURLConnection.HTTP_SERVER_ERROR);
        server.log();
        String agent = System.getProperty("java.version");
        System.out.println(agent.startsWith("17"));
        show("default", () -> new URL("http://127.0.0.1/").openConnection().getURL().getDefaultPort());
    }

    /** One of a program itself. */
    private static final class Own extends HttpURLConnection {
        private final String start;

        Own(String start) throws Exception {
            super(new URL("http://a/b"));
            this.start = start;
        }

        public void disconnect() {}

        public boolean usingProxy() {
            return false;
        }

        public void connect() {
            connected = true;
        }

        public String getHeaderField(int n) {
            return n == 0 ? start : null;
        }

        public InputStream getInputStream() throws java.io.IOException {
            if (start == null) throw new java.io.IOException("none");
            return null;
        }

        String state() {
            return method + chunkLength + fixedContentLength + fixedContentLengthLong + responseCode + responseMessage + instanceFollowRedirects + getErrorStream();
        }
    }

    private static void base() throws Exception {
        for (String start : new String[] {null, "HTTP/1.1 200 OK then", "HTTP/1.1 200", "HTTP/1.1 200 ", "HTTP/1.x", "HTTP/1.1 x y", "HTTP/2 200 OK", "", "HTTP/1.1"}) {
            Own own = new Own(start);
            show("own " + start, () -> own.getResponseCode() + " " + own.getResponseMessage() + " " + own.state());
        }
        Own own = new Own("a");
        own.setChunkedStreamingMode(-5);
        System.out.println(own.state());
        Own fixed = new Own("a");
        fixed.setFixedLengthStreamingMode(5);
        System.out.println(fixed.state());
        fixed.setFixedLengthStreamingMode(5L);
        System.out.println(fixed.state());
        fixed.connect();
        Main.run("own method", () -> fixed.setRequestMethod("PUT"));
        Main.run("own bad method", () -> own.setRequestMethod("PATCH"));
        Main.run("own fixed", () -> fixed.setFixedLengthStreamingMode(1));
        Main.run("own chunked", () -> fixed.setChunkedStreamingMode(1));
        Main.run("own authenticator", () -> own.setAuthenticator(new Authenticator() {}));
        show("own string", own::toString);
    }

    /** Says what it was asked, and gives the same each time. */
    private static final class Jar extends CookieHandler {
        private final Server server;

        Jar(Server server) {
            this.server = server;
        }

        public Map<String, List<String>> get(URI uri, Map<String, List<String>> asked) {
            System.out.println("cookies for " + server.clean(uri + " " + sorted(asked)));
            return Map.of("Cookie", List.of("one=1", "two=2"));
        }

        public void put(URI uri, Map<String, List<String>> answer) {
            System.out.println("cookies from " + server.clean(uri + " " + sorted(answer)));
        }
    }
}
