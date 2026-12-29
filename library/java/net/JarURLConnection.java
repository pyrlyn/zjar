package java.net;

import java.io.IOException;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import jdk.internal.loader.ResourceHandler;
import sun.net.www.protocol.PathBytes;

public abstract class JarURLConnection extends URLConnection {
    private final URL jarFileURL;
    private final String entryName;
    /** That to the JAR itself. */
    protected URLConnection jarFileURLConnection;

    protected JarURLConnection(URL url) throws MalformedURLException {
        super(url);
        if (url.handler instanceof ResourceHandler resource) {
            jarFileURL = null;
            entryName = resource.name;
            return;
        }
        String spec = url.getFile();
        int end = spec.indexOf("!/");
        if (end < 0) throw new MalformedURLException("no !/ found in url spec:" + spec);
        jarFileURL = new URL(spec.substring(0, end));
        entryName = end + 2 == spec.length() ? null : PathBytes.decode(spec.substring(end + 2));
    }

    public URL getJarFileURL() {
        return jarFileURL;
    }

    public String getEntryName() {
        return entryName;
    }

    public abstract JarFile getJarFile() throws IOException;

    public Manifest getManifest() throws IOException {
        return getJarFile().getManifest();
    }

    public JarEntry getJarEntry() throws IOException {
        return entryName == null ? null : getJarFile().getJarEntry(entryName);
    }

    public Attributes getAttributes() throws IOException {
        JarEntry entry = getJarEntry();
        return entry == null ? null : entry.getAttributes();
    }

    public Attributes getMainAttributes() throws IOException {
        Manifest manifest = getManifest();
        return manifest == null ? null : manifest.getMainAttributes();
    }
}
