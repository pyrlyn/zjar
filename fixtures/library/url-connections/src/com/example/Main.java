package com.example;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

/** Connections with files, with JARs and with nothing. */
public class Main {
    private interface Call {
        Object run() throws Exception;
    }

    private static Path path;

    private static void show(String what, Call call) {
        try {
            System.out.println("  " + what + ": " + String.valueOf(call.run()).replace(path.toString(), "PATH"));
        } catch (Exception e) {
            System.out.println("  " + what + " throws " + e.toString().replace(path.toString(), "PATH") + (e.getCause() == null ? "" : " by " + e.getCause().toString().replace(path.toString(), "PATH")));
        }
    }

    private static Object done(Runnable run) {
        run.run();
        return "done";
    }

    private static String text(InputStream in) throws IOException {
        try (in) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\n", "|").replace("\r", "");
        }
    }

    private static void state(URLConnection connection) {
        show("in", () -> connection.getDoInput() + " " + connection.getDoOutput() + " " + connection.getUseCaches() + " " + connection.getAllowUserInteraction() + " " + connection.getIfModifiedSince());
        show("times", () -> connection.getConnectTimeout() + " " + connection.getReadTimeout() + " " + connection.getDefaultUseCaches());
        show("set in", () -> done(() -> connection.setDoInput(true)));
        show("set out", () -> done(() -> connection.setDoOutput(true)));
        show("set caches", () -> done(() -> connection.setUseCaches(connection.getUseCaches())));
        show("set interaction", () -> done(() -> connection.setAllowUserInteraction(true)));
        show("set modified", () -> done(() -> connection.setIfModifiedSince(5)));
        show("set timeouts", () -> done(() -> {
            connection.setConnectTimeout(1);
            connection.setReadTimeout(2);
        }));
        show("negative", () -> done(() -> connection.setConnectTimeout(-1)));
        show("negative", () -> done(() -> connection.setReadTimeout(-1)));
        show("set property", () -> done(() -> connection.setRequestProperty("a", "b")));
        show("add property", () -> done(() -> connection.addRequestProperty("A", "c")));
        show("no property", () -> done(() -> connection.setRequestProperty(null, "c")));
        show("property", () -> connection.getRequestProperty("a") + " " + connection.getRequestProperty(null));
        show("properties", () -> connection.getRequestProperties());
    }

    private static void fields(URLConnection connection) {
        show("fields", () -> connection.getHeaderFields());
        show("length", () -> connection.getContentLength() + " " + connection.getContentLengthLong());
        show("type", () -> connection.getContentType() + " " + connection.getContentEncoding());
        show("fields", () -> connection.getHeaderFields());
        show("dates", () -> connection.getLastModified() + " " + connection.getDate() + " " + connection.getExpiration());
        for (int i = -1; i < 4; i++) {
            int n = i;
            show("field " + n, () -> connection.getHeaderFieldKey(n) + "=" + connection.getHeaderField(n));
        }
        show("named", () -> connection.getHeaderField("CONTENT-length") + " " + connection.getHeaderField("nix") + " " + connection.getHeaderFieldInt("content-length", -5) + " " + connection.getHeaderFieldInt("content-type", -5));
        show("dated", () -> connection.getHeaderFieldDate("last-modified", -5) + " " + connection.getHeaderFieldLong("content-length", -5));
    }

    private static void both(String what, URL url) throws IOException {
        System.out.println(what);
        show("text", () -> text(url.openStream()));
        URLConnection connection = url.openConnection();
        show("connection", () -> connection);
        state(connection);
        fields(connection);
        show("stream", () -> connection.getInputStream() == connection.getInputStream());
        show("read", () -> text(connection.getInputStream()));
        show("output", () -> connection.getOutputStream());
        show("connect", () -> {
            connection.connect();
            return connection.getURL() == url;
        });
        state(connection);
        URLConnection other = url.openConnection();
        show("length first", () -> other.getContentLength() + " " + other.getContentType());
    }

    private static void jar(URL url) throws IOException {
        JarURLConnection connection = (JarURLConnection) url.openConnection();
        connection.setUseCaches(false);
        show("jar", () -> connection.getJarFileURL() + " " + connection.getEntryName());
        show("entry", () -> connection.getJarEntry());
        show("attributes", () -> connection.getAttributes() == null ? null : connection.getAttributes().getValue("Mine"));
        show("main attributes", () -> connection.getMainAttributes().getValue("Whole"));
        show("manifest", () -> connection.getManifest().getEntries().keySet());
        show("file", () -> connection.getJarFile().size() + " " + (connection.getJarFile() == connection.getJarFile()));
        show("shared", () -> ((JarURLConnection) url.openConnection()).getJarFile() == ((JarURLConnection) url.openConnection()).getJarFile());
    }

    private static final class Nothing extends URLConnection {
        Nothing(URL url) {
            super(url);
        }

        public void connect() {
            connected = true;
        }
    }

    private static void write() throws IOException {
        Files.writeString(path.resolve("a b.txt"), "hello\nthere");
        Files.writeString(path.resolve("nothing"), "");
        Files.writeString(path.resolve("page"), "<html>");
        Files.writeString(path.resolve("é.nix"), "é");
        Files.createDirectory(path.resolve("directory"));
        for (String name : new String[] {"a b.txt", "nothing", "page", "é.nix"}) if (!path.resolve(name).toFile().setLastModified(1234567000L + name.length() * 86_400_000L * 40)) throw new IOException(name);
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().putValue("Whole", "yes");
        Attributes own = new Attributes();
        own.putValue("Mine", "also");
        manifest.getEntries().put("a/b c.txt", own);
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(path.resolve("x.jar")), manifest)) {
            for (String[] entry : new String[][] {{"a/", ""}, {"a/b c.txt", "in a JAR"}, {"a/page", "<html>x"}, {"a/ü", "ü"}, {"empty.gif", ""}}) {
                out.putNextEntry(new JarEntry(entry[0]));
                out.write(entry[1].getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        if (!path.resolve("x.jar").toFile().setLastModified(1234567000L)) throw new IOException("x.jar");
    }

    private static void files() throws Exception {
        String root = "file:" + path + "/";
        both("text", path.resolve("a b.txt").toUri().toURL());
        both("page", new URL(root + "page?query#ref"));
        both("letter", new URL(root + "%C3%A9.nix"));
        both("nothing", new URL(root + "nothing"));
        both("named by the query", new URL(root + "nothing?x.txt"));
        URLConnection encoded = new URL(root + "nothing?x.txt").openConnection();
        encoded.setRequestProperty("Content-Encoding", "gzip");
        encoded.setRequestProperty("Content-Length", "77");
        fields(encoded);
        URLConnection typed = new URL(root + "nothing").openConnection();
        typed.setRequestProperty("content-TYPE", "mine");
        fields(typed);
        both("missing", new URL(root + "missing.txt"));
        both("here", new URL("file://localhost" + path + "/page"));
        for (String wrong : new String[] {"%zz", "%ff", "%", "%4", "%+1", "%00"}) show(wrong, () -> new URL(root + "nothing" + wrong).openConnection());
        show("null", () -> new URL(root + "%00").openStream());
        URL dir = path.resolve("directory").toUri().toURL();
        show("directory", () -> dir);
        show("file", () -> new File(dir.toURI()).isDirectory());
    }

    private static void jars() throws Exception {
        String root = "jar:file:" + path + "/x.jar!/";
        for (String name : new String[] {"a/b%20c.txt", "a/page", "a/%C3%BC", "empty.gif", "a/", "nix.txt", "", "META-INF/MANIFEST.MF"}) {
            both("entry " + name, new URL(root + name));
            jar(new URL(root + name));
        }
        both("no jar", new URL("jar:file:" + path + "/nix.jar!/a"));
        both("no zip", new URL("jar:file:" + path + "/page!/a"));
        show("beside", () -> text(new URL(new URL(root + "a/page"), "b%20c.txt").openStream()));
    }

    private static void base() throws Exception {
        URLConnection nothing = new Nothing(new URL("file:/x"));
        System.out.println("nothing");
        show("nothing", () -> nothing);
        fields(nothing);
        show("input", () -> nothing.getInputStream());
        show("output", () -> nothing.getOutputStream());
        nothing.setRequestProperty("A", "b");
        nothing.addRequestProperty("a", "c");
        nothing.addRequestProperty("n", null);
        nothing.setRequestProperty("Z", "1");
        nothing.setRequestProperty("z", "2");
        show("property", () -> nothing.getRequestProperty("a") + nothing.getRequestProperty("A") + nothing.getRequestProperty("Z") + nothing.getRequestProperty("n") + nothing.getRequestProperty(null));
        show("properties", () -> nothing.getRequestProperties());
        show("change", () -> nothing.getRequestProperties().remove("n"));
        state(nothing);
        nothing.connect();
        state(nothing);
        URLConnection.setDefaultAllowUserInteraction(true);
        URLConnection.setDefaultUseCaches("NIX", false);
        URLConnection.setDefaultUseCaches("jar", false);
        System.out.println(URLConnection.getDefaultAllowUserInteraction() + " " + URLConnection.getDefaultUseCaches("nix") + " " + URLConnection.getDefaultUseCaches("file"));
        URLConnection other = new Nothing(null);
        System.out.println(other + " " + other.getAllowUserInteraction() + " " + other.getUseCaches() + " " + new Nothing(new URL("jar:file:x!/")).getUseCaches());
        other.setDefaultUseCaches(false);
        System.out.println(new Nothing(null).getUseCaches() + " " + new Nothing(new URL("jar:file:x!/")).getUseCaches() + " " + URLConnection.getDefaultUseCaches("jar") + " " + URLConnection.getDefaultUseCaches("file"));
        show("no protocol", () -> URLConnection.getDefaultUseCaches(null));
        show("no protocol", () -> done(() -> URLConnection.setDefaultUseCaches(null, true)));
        show("decoded", () -> URLDecoder.decode("a%20b", StandardCharsets.UTF_8));
    }

    public static void main(String[] args) throws Exception {
        path = Files.createTempDirectory("zjar");
        write();
        files();
        jars();
        base();
        try (var all = Files.walk(path)) {
            for (Path one : all.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(one);
        }
    }
}
