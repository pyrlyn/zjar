package sun.net.www.protocol.jar;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.zip.ZipFile;
import sun.net.www.protocol.Handlers;
import sun.net.www.protocol.PathBytes;
import sun.net.www.protocol.file.FileURLConnection;

public class JarURLConnection extends java.net.JarURLConnection {
    /** Those that stay open, by their addresses. */
    private static final Map<String, JarFile> open = new HashMap<>();

    private JarFile jar;
    private JarEntry entry;
    private String type;

    /** Closes the JAR too, if nobody else can use it. */
    private static final class EntryStream extends FilterInputStream {
        private final JarFile jar;

        EntryStream(InputStream in, JarFile jar) {
            super(in);
            this.jar = jar;
        }

        public void close() throws IOException {
            try {
                super.close();
            } finally {
                if (jar != null) jar.close();
            }
        }
    }

    JarURLConnection(URL url) throws MalformedURLException, IOException {
        super(url);
        jarFileURLConnection = connection(getJarFileURL());
        jarFileURLConnection.setUseCaches(useCaches);
    }

    /** Java makes a copy of a JAR that is not a file. */
    private static FileURLConnection connection(URL url) throws IOException {
        if (url.openConnection() instanceof FileURLConnection file) return file;
        Handlers.stop("a JAR with the protocol " + url.getProtocol());
        return null;
    }

    private static JarFile opened(URL url) throws IOException {
        Runtime.Version version = "runtime".equals(url.getRef()) ? JarFile.runtimeVersion() : JarFile.baseVersion();
        return new JarFile(new File(PathBytes.decode(url.getFile())), true, ZipFile.OPEN_READ, version);
    }

    private static JarFile shared(URL url) throws IOException {
        synchronized (open) {
            JarFile jar = open.get(url.toString());
            if (jar == null) {
                jar = opened(url);
                open.put(url.toString(), jar);
            }
            return jar;
        }
    }

    private FileNotFoundException missing() {
        return new FileNotFoundException("JAR entry " + getEntryName() + " not found in " + jar.getName());
    }

    public void connect() throws IOException {
        if (connected) return;
        jar = getUseCaches() ? shared(getJarFileURL()) : opened(getJarFileURL());
        if (getEntryName() != null) {
            entry = jar.getJarEntry(getEntryName());
            if (entry == null) {
                FileNotFoundException problem = missing();
                if (!getUseCaches()) jar.close();
                throw problem;
            }
        }
        if (getUseCaches()) {
            // Like Java, which goes on with another connection, so what the program set is gone.
            jarFileURLConnection = connection(getJarFileURL());
            jarFileURLConnection.setUseCaches(true);
        }
        connected = true;
    }

    public JarFile getJarFile() throws IOException {
        connect();
        return jar;
    }

    public JarEntry getJarEntry() throws IOException {
        connect();
        return entry;
    }

    public InputStream getInputStream() throws IOException {
        connect();
        if (getEntryName() == null) throw new IOException("no entry name specified");
        return new EntryStream(jar.getInputStream(entry), getUseCaches() ? null : jar);
    }

    public int getContentLength() {
        long length = getContentLengthLong();
        return length > Integer.MAX_VALUE ? -1 : (int) length;
    }

    public long getContentLengthLong() {
        try {
            connect();
            return entry == null ? jarFileURLConnection.getContentLengthLong() : getJarEntry().getSize();
        } catch (IOException e) {
            return -1;
        }
    }

    public String getContentType() {
        if (type != null) return type;
        if (getEntryName() == null) {
            type = "x-java/jar";
            return type;
        }
        InputStream in = null;
        try {
            connect();
            in = jar.getInputStream(entry);
        } catch (IOException e) {
            // Then the name has to do.
        }
        type = typeOf(in, getEntryName());
        return type;
    }

    /** By the first bytes, if there are any, or else by the name. */
    public static String typeOf(InputStream in, String name) {
        String type = null;
        if (in != null) {
            try (in) {
                type = guessContentTypeFromStream(new BufferedInputStream(in));
            } catch (IOException e) {
                // Then the name has to do.
            }
        }
        if (type == null) type = guessContentTypeFromName(name);
        return type == null ? "content/unknown" : type;
    }

    public String getHeaderField(String name) {
        return jarFileURLConnection.getHeaderField(name);
    }

    public void setRequestProperty(String key, String value) {
        jarFileURLConnection.setRequestProperty(key, value);
    }

    public String getRequestProperty(String key) {
        return jarFileURLConnection.getRequestProperty(key);
    }

    public void addRequestProperty(String key, String value) {
        jarFileURLConnection.addRequestProperty(key, value);
    }

    public Map<String, List<String>> getRequestProperties() {
        return jarFileURLConnection.getRequestProperties();
    }

    public void setAllowUserInteraction(boolean allowuserinteraction) {
        jarFileURLConnection.setAllowUserInteraction(allowuserinteraction);
    }

    public boolean getAllowUserInteraction() {
        return jarFileURLConnection.getAllowUserInteraction();
    }

    public void setUseCaches(boolean usecaches) {
        jarFileURLConnection.setUseCaches(usecaches);
    }

    public boolean getUseCaches() {
        return jarFileURLConnection.getUseCaches();
    }

    public void setIfModifiedSince(long ifmodifiedsince) {
        jarFileURLConnection.setIfModifiedSince(ifmodifiedsince);
    }

    public void setDefaultUseCaches(boolean defaultusecaches) {
        jarFileURLConnection.setDefaultUseCaches(defaultusecaches);
    }

    public boolean getDefaultUseCaches() {
        return jarFileURLConnection.getDefaultUseCaches();
    }
}
