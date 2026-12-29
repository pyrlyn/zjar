package jdk.internal.loader;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.List;
import java.util.Map;
import sun.net.www.URLConnection;
import sun.net.www.protocol.Handlers;

/** To a resource that was a file in a directory. */
final class ResourceFile extends URLConnection {
    private final ResourceHandler handler;
    private InputStream in;
    private boolean known;

    ResourceFile(URL url, ResourceHandler handler) {
        super(url);
        this.handler = handler;
    }

    private static void stop() {
        Handlers.stop("the file of a resource");
    }

    public void connect() {
        if (!connected) in = handler.open();
        connected = true;
    }

    public synchronized InputStream getInputStream() throws IOException {
        connect();
        return in;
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

    /** Without the date of the file, which nobody noted. */
    protected boolean findFields() {
        if (known) return true;
        known = true;
        String type = guessContentTypeFromName(handler.name);
        if (type != null) addField("content-type", type);
        addField("content-length", String.valueOf(getContentLengthLong()));
        return true;
    }

    protected String typeOfName() {
        return guessContentTypeFromName(handler.name);
    }

    public long getLastModified() {
        stop();
        return 0;
    }

    public String getHeaderField(String name) {
        if ("last-modified".equalsIgnoreCase(name)) stop();
        return super.getHeaderField(name);
    }

    public String getHeaderField(int n) {
        stop();
        return null;
    }

    public String getHeaderFieldKey(int n) {
        stop();
        return null;
    }

    public Map<String, List<String>> getHeaderFields() {
        stop();
        return null;
    }
}
