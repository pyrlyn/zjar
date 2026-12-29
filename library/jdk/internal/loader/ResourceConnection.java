package jdk.internal.loader;

import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import sun.net.www.Handlers;

/** To a resource that was in a JAR. */
final class ResourceConnection extends JarURLConnection {
    private final ResourceHandler handler;

    ResourceConnection(URL url, ResourceHandler handler) throws MalformedURLException {
        super(url);
        this.handler = handler;
    }

    private static void stop() {
        Handlers.stop("the JAR of a resource");
    }

    public void connect() {
        connected = true;
    }

    public URL getJarFileURL() {
        stop();
        return null;
    }

    public JarFile getJarFile() throws IOException {
        stop();
        return null;
    }

    public JarEntry getJarEntry() throws IOException {
        stop();
        return null;
    }

    public InputStream getInputStream() throws IOException {
        connect();
        return handler.open();
    }

    public int getContentLength() {
        return (int) getContentLengthLong();
    }

    public long getContentLengthLong() {
        connect();
        try (InputStream in = handler.open()) {
            return in.available();
        } catch (IOException e) {
            throw new InternalError(e);
        }
    }

    public String getContentType() {
        connect();
        return sun.net.www.protocol.jar.JarURLConnection.typeOf(handler.open(), handler.name);
    }

    /** Java has these three of the JAR, and no others. */
    public String getHeaderField(String name) {
        if ("content-length".equalsIgnoreCase(name) || "content-type".equalsIgnoreCase(name) || "last-modified".equalsIgnoreCase(name)) stop();
        return null;
    }

    // Java gives these to the connection with the file, which takes them and forgets them.

    public void setRequestProperty(String key, String value) {}

    public void addRequestProperty(String key, String value) {}

    public String getRequestProperty(String key) {
        return null;
    }

    public Map<String, List<String>> getRequestProperties() {
        return Map.of();
    }
}
