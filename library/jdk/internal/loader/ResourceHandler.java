package jdk.internal.loader;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.util.function.LongFunction;
import sun.net.www.protocol.Handlers;

/** Of the address of one resource. It says nothing of the JAR that the resource was in when the program was built. */
public final class ResourceHandler extends URLStreamHandler {
    public final String name;
    public final long resource;
    private final boolean inDirectory;
    private final LongFunction<InputStream> streams;

    private ResourceHandler(String name, long resource, boolean inDirectory, LongFunction<InputStream> streams) {
        this.name = name;
        this.resource = resource;
        this.inDirectory = inDirectory;
        this.streams = streams;
    }

    public static URL address(String name, long resource, boolean inDirectory, LongFunction<InputStream> streams) {
        ResourceHandler handler = new ResourceHandler(name, resource, inDirectory, streams);
        try {
            return new URL(null, inDirectory ? "file:" : "jar:", handler);
        } catch (MalformedURLException e) {
            throw new InternalError(e);
        }
    }

    InputStream open() {
        return streams.apply(resource);
    }

    protected void parseURL(URL u, String spec, int start, int limit) {
        if (start < limit) Handlers.stop("an address beside a resource");
        setURL(u, u.getProtocol(), "", -1, inDirectory ? "" : null, null, "", null, u.getRef());
    }

    protected URLConnection openConnection(URL u) throws IOException {
        return inDirectory ? new ResourceFile(u, this) : new ResourceConnection(u, this);
    }

    protected String toExternalForm(URL u) {
        return u.getFile();
    }
}
