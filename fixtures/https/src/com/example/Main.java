package com.example;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URL;
import java.net.URLConnection;
import java.util.Arrays;
import java.util.List;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

public class Main {
    interface Try {
        Object run() throws Exception;
    }

    /** Without the ports, which are other ones each time. */
    static String plain(Object o) {
        return String.valueOf(o).replaceAll("(port=|localhost:|127.0.0.1:)[0-9]+", "$1PORT").replaceAll("@[0-9a-f]+", "@");
    }

    static void show(String what, Try it) {
        try {
            System.out.println(what + ": " + plain(it.run()));
        } catch (Exception e) {
            System.out.println(what + ": " + plain(e));
            // Java has more of them, one with the date of the certificate.
            Throwable cause = e.getCause();
            for (int i = 0; i < 2 && cause != null; i++, cause = cause.getCause()) System.out.println("  by " + plain(cause));
        }
    }

    static String text(URLConnection to) throws IOException {
        try (InputStream in = to.getInputStream()) {
            return new String(in.readAllBytes());
        }
    }

    static HttpsURLConnection to(int port, String path) throws IOException {
        return (HttpsURLConnection) new URL("https://localhost:" + port + path).openConnection();
    }

    static String echo(Socket one, String text) throws IOException {
        one.getOutputStream().write(text.getBytes());
        one.getOutputStream().flush();
        return new String(one.getInputStream().readNBytes(text.length()));
    }

    static void web(int[] ports) {
        int good = ports[0];
        show("text", () -> text(to(good, "/a/b?c")));
        show("class", () -> to(good, "/").getClass().getName() + " " + new URL("https://localhost/").getDefaultPort());
        show("address", () -> to(good, "/x"));
        show("fields", () -> {
            HttpsURLConnection one = to(good, "/fields");
            return one.getResponseCode() + " " + one.getResponseMessage() + " " + one.getContentLength() + " " + one.getHeaderField(0) + " " + one.getRequestMethod();
        });
        show("session", () -> {
            HttpsURLConnection one = to(good, "/");
            one.connect();
            SSLSession session = one.getSSLSession().get();
            return session.getPeerHost() + " " + (session.getPeerPort() == good) + " " + session.getProtocol().startsWith("TLSv1.") + " " + one.getCipherSuite().startsWith("TLS_") + " " + session.isValid() + " " + text(one);
        });
        show("session after", () -> {
            HttpsURLConnection one = to(good, "/");
            text(one);
            return one.getCipherSuite().startsWith("TLS_");
        });
        show("session at the end", () -> {
            HttpsURLConnection one = to(good, "/");
            one.getInputStream().readAllBytes();
            return one.getCipherSuite().startsWith("TLS_");
        });
        show("session after disconnect", () -> {
            HttpsURLConnection one = to(good, "/");
            one.connect();
            one.disconnect();
            return one.getCipherSuite().startsWith("TLS_");
        });
        show("fields of the other one", () -> {
            HttpsURLConnection one = to(good, "/fields");
            one.setConnectTimeout(1000);
            one.setReadTimeout(5000);
            one.setUseCaches(false);
            one.setInstanceFollowRedirects(false);
            one.setIfModifiedSince(1000);
            one.setRequestProperty("X-One", "1");
            one.addRequestProperty("X-One", "2");
            return one.getConnectTimeout() + " " + one.getReadTimeout() + " " + one.getUseCaches() + " " + one.getInstanceFollowRedirects() + " " + one.getIfModifiedSince() + " " + one.getRequestProperties() + " " + one.usingProxy() + " " + one.getDoInput() + one.getDoOutput() + " " + one.getContentLengthLong() + " " + one.getHeaderFieldKey(1);
        });
        show("before", () -> to(good, "/").getCipherSuite());
        show("session before", () -> to(good, "/").getSSLSession());
        show("sent", () -> {
            HttpsURLConnection one = to(good, "/post");
            one.setDoOutput(true);
            one.setRequestProperty("Content-Type", "text/plain");
            try (OutputStream out = one.getOutputStream()) {
                out.write("some data".getBytes());
            }
            return text(one);
        });
        show("chunks", () -> {
            HttpsURLConnection one = to(good, "/chunks");
            one.setDoOutput(true);
            one.setChunkedStreamingMode(1000);
            byte[] data = new byte[50_000];
            Arrays.fill(data, (byte) 'x');
            one.getOutputStream().write(data);
            return text(one).length();
        });
        show("large", () -> {
            try (InputStream in = to(good, "/large").getInputStream()) {
                return in.readAllBytes().length;
            }
        });
        show("gone", () -> text(to(good, "/gone")));
        show("moved", () -> {
            HttpsURLConnection one = to(good, "/moved");
            return text(one) + " " + one.getURL();
        });
        show("moved to HTTP", () -> to(good, "/plain").getResponseCode());
        show("address as text", () -> text(new URL("https://127.0.0.1:" + good + "/ip").openConnection()));
        show("many", () -> {
            int count = 0;
            for (int i = 0; i < 20; i++) count += text(to(good, "/" + i)).length();
            return count;
        });
    }

    static void wrong(int[] ports) {
        show("other name", () -> text(to(ports[1], "/")));
        show("other name in the text", () -> text(new URL("https://127.0.0.1:" + ports[1] + "/").openConnection()));
        show("no names", () -> text(to(ports[2], "/")));
        show("no names in the text", () -> text(new URL("https://127.0.0.1:" + ports[2] + "/").openConnection()));
        show("old", () -> text(to(ports[3], "/")));
        show("unknown", () -> text(to(ports[4], "/")));
        show("signed by one that may not", () -> text(to(ports[5], "/")));
        show("twice", () -> {
            HttpsURLConnection one = to(ports[4], "/");
            try {
                one.getInputStream();
            } catch (IOException e) {
                System.out.println(one.getErrorStream() + " " + one.getHeaderFields());
            }
            return one.getResponseCode();
        });
        show("no TLS", () -> text(to(ports[6], "/")));
        show("silent", () -> {
            HttpsURLConnection one = to(ports[8], "/");
            one.setReadTimeout(200);
            return text(one);
        });
        show("ends", () -> text(to(ports[9], "/")));
        show("closed", () -> text(to(1, "/")));
        HostnameVerifier all = (host, session) -> {
            System.out.println("asked for " + host + " " + session.getPeerHost());
            return true;
        };
        show("verifier says no", () -> {
            HttpsURLConnection one = to(ports[1], "/verified");
            one.setHostnameVerifier((host, session) -> false);
            return text(one);
        });
        show("verifier", () -> {
            HttpsURLConnection one = to(ports[1], "/verified");
            one.setHostnameVerifier(all);
            return text(one) + (one.getHostnameVerifier() == all);
        });
        show("verifier not needed", () -> {
            HttpsURLConnection one = to(ports[0], "/verified");
            one.setHostnameVerifier(all);
            return text(one);
        });
        show("verifier does not help", () -> {
            HttpsURLConnection one = to(ports[4], "/verified");
            one.setHostnameVerifier(all);
            return text(one);
        });
        show("null", () -> {
            to(1, "/").setHostnameVerifier(null);
            return 0;
        });
        show("null factory", () -> {
            to(1, "/").setSSLSocketFactory(null);
            return 0;
        });
    }

    static void sockets(int[] ports) {
        int port = ports[7];
        SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
        show("echo", () -> {
            try (SSLSocket one = (SSLSocket) factory.createSocket("localhost", port)) {
                one.startHandshake();
                one.startHandshake();
                return echo(one, "hello") + " " + one.getSession().isValid() + " " + one.isConnected() + one.isBound() + one.isClosed() + " " + (one.getPort() == port) + " " + one.getInetAddress() + " " + one.getUseClientMode();
            }
        });
        show("text of it", () -> {
            try (Socket one = factory.createSocket("localhost", port)) {
                return one.toString().replaceAll("[(][0-9]+", "(");
            }
        });
        show("before the handshake", () -> {
            try (SSLSocket one = (SSLSocket) factory.createSocket(InetAddress.getByName("localhost"), port)) {
                return one.getHandshakeSession() + " " + one.getSoTimeout() + " " + echo(one, "without a handshake");
            }
        });
        show("failed session", () -> {
            try (SSLSocket one = (SSLSocket) factory.createSocket("localhost", ports[4])) {
                SSLSession session = one.getSession();
                return session.getProtocol() + " " + session.getCipherSuite() + " " + session.isValid();
            }
        });
        show("name is not checked", () -> {
            try (SSLSocket one = (SSLSocket) factory.createSocket("localhost", ports[1])) {
                one.startHandshake();
                return "ok";
            }
        });
        show("name is checked", () -> {
            try (SSLSocket one = (SSLSocket) factory.createSocket("localhost", ports[1])) {
                SSLParameters parameters = one.getSSLParameters();
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                one.setSSLParameters(parameters);
                one.startHandshake();
                return "ok";
            }
        });
        show("layered", () -> {
            Socket under = new Socket("localhost", port);
            SSLSocket one = (SSLSocket) factory.createSocket(under, "localhost", port, true);
            String text = echo(one, "layered");
            one.close();
            return text + " " + under.isClosed() + " " + one.isClosed();
        });
        show("layered and left open", () -> {
            Socket under = new Socket("localhost", port);
            SSLSocket one = (SSLSocket) factory.createSocket(under, "localhost", port, false);
            String text = echo(one, "layered");
            one.close();
            boolean closed = under.isClosed();
            under.close();
            return text + " " + closed;
        });
        show("time limit", () -> {
            try (Socket one = factory.createSocket("localhost", port)) {
                one.setSoTimeout(100);
                echo(one, "x");
                try {
                    return one.getInputStream().read();
                } catch (java.net.SocketTimeoutException e) {
                    return e.getMessage() + " " + echo(one, "again");
                }
            }
        });
        show("end", () -> {
            try (Socket one = factory.createSocket("localhost", port)) {
                one.getOutputStream().write('!');
                InputStream in = one.getInputStream();
                System.out.println(in.read());
                System.out.println(in.read());
                System.out.println(one.isInputShutdown() + " " + one.isOutputShutdown() + " " + one.isClosed());
                return one.getInputStream();
            }
        });
        show("after close", () -> {
            Socket one = factory.createSocket("localhost", port);
            echo(one, "x");
            one.close();
            one.close();
            return echo(one, "y");
        });
        show("closed by another thread", () -> {
            Socket one = factory.createSocket("localhost", port);
            echo(one, "x");
            Thread other = new Thread(() -> {
                try {
                    Thread.sleep(100);
                    one.close();
                } catch (Exception e) {
                    System.out.println(e);
                }
            });
            other.start();
            try {
                return one.getInputStream().read();
            } finally {
                other.join();
            }
        });
        show("two threads", () -> {
            try (Socket one = factory.createSocket("localhost", port)) {
                byte[] all = new byte[200_000];
                for (int i = 0; i < all.length; i++) all[i] = (byte) ('a' + i % 26);
                Thread writer = new Thread(() -> {
                    try {
                        one.getOutputStream().write(all);
                    } catch (IOException e) {
                        System.out.println(e);
                    }
                });
                writer.start();
                byte[] back = one.getInputStream().readNBytes(all.length);
                writer.join();
                return Arrays.equals(all, back);
            }
        });
        show("not connected", () -> {
            try (Socket one = factory.createSocket()) {
                System.out.println(one.isConnected() + " " + one.toString().replaceAll("[(][0-9]+", "("));
                one.connect(new java.net.InetSocketAddress("localhost", port));
                return echo(one, "connected");
            }
        });
        show("not connected at all", () -> factory.createSocket().getInputStream());
        show("half", () -> {
            try (Socket one = factory.createSocket("localhost", port)) {
                one.sendUrgentData(1);
                return 0;
            }
        });
        show("protocols", () -> {
            try (SSLSocket one = (SSLSocket) factory.createSocket("localhost", port)) {
                one.setEnabledProtocols(new String[] {"TLSv1.2"});
                return Arrays.toString(one.getEnabledProtocols()) + echo(one, " ok ") + one.getSession().getProtocol();
            }
        });
        show("unknown protocol", () -> {
            try (SSLSocket one = (SSLSocket) factory.createSocket("localhost", port)) {
                one.setEnabledProtocols(new String[] {"TLSv9"});
                return 0;
            }
        });
        show("no protocol", () -> {
            try (SSLSocket one = (SSLSocket) factory.createSocket("localhost", port)) {
                one.setEnabledProtocols(new String[] {});
                return echo(one, "x");
            }
        });
        show("nulls", () -> {
            try (SSLSocket one = (SSLSocket) factory.createSocket("localhost", port)) {
                one.setEnabledProtocols(null);
                return 0;
            }
        });
    }

    static void contexts(int[] ports) {
        show("context", () -> {
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, null, null);
            HttpsURLConnection one = to(ports[0], "/context");
            one.setSSLSocketFactory(context.getSocketFactory());
            return context.getProtocol() + " " + text(one);
        });
        show("default context", () -> {
            SSLContext context = SSLContext.getDefault();
            return context.getProtocol() + " " + (context == SSLContext.getDefault()) + " " + text(to(ports[0], "/"));
        });
        show("context without init", () -> SSLContext.getInstance("TLSv1.2").getSocketFactory());
        show("init of the default", () -> {
            SSLContext.getInstance("Default").init(null, null, null);
            return 0;
        });
        show("no such context", () -> SSLContext.getInstance("TLSv9"));
        show("null context", () -> SSLContext.getInstance(null));
        for (String name : List.of("TLS", "SSL", "TLSv1", "TLSv1.1", "TLSv1.2", "TLSv1.3")) show(name, () -> SSLContext.getInstance(name).getProtocol());
        show("own default verifier", () -> {
            HostnameVerifier old = HttpsURLConnection.getDefaultHostnameVerifier();
            System.out.println(old.verify("localhost", null));
            HttpsURLConnection.setDefaultHostnameVerifier((host, session) -> host.equals("localhost"));
            String text = text(to(ports[1], "/default"));
            HttpsURLConnection.setDefaultHostnameVerifier(old);
            return text;
        });
        show("default factory", () -> HttpsURLConnection.getDefaultSSLSocketFactory() == HttpsURLConnection.getDefaultSSLSocketFactory());
    }

    public static void main(String[] args) throws Exception {
        int[] ports = Arrays.stream(args).skip(1).mapToInt(Integer::parseInt).toArray();
        System.setProperty("javax.net.ssl.trustStore", args[0]);
        web(ports);
        wrong(ports);
        sockets(ports);
        contexts(ports);
        Trusts.all(ports);
        Client.all(ports);
        Tunnels.all(ports);
        HttpURLConnection plain = (HttpURLConnection) new URL("http://localhost:" + ports[6] + "/").openConnection();
        System.out.println(plain.getResponseCode() + " " + (plain instanceof HttpsURLConnection));
    }
}
