package java.util.jar;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class JarInputStream extends ZipInputStream {
    private final boolean verify;
    private Manifest man;
    /** The entry after the manifest, until somebody asks for it. */
    private JarEntry first;

    public JarInputStream(InputStream in) throws IOException {
        this(in, true);
    }

    public JarInputStream(InputStream in, boolean verify) throws IOException {
        super(in);
        this.verify = verify;
        JarEntry e = (JarEntry) super.getNextEntry();
        if (e != null && e.getName().equalsIgnoreCase("META-INF/")) e = (JarEntry) super.getNextEntry();
        if (e != null && e.getName().equalsIgnoreCase(JarFile.MANIFEST_NAME)) {
            Manifest read = new Manifest(new ByteArrayInputStream(readAllBytes()));
            man = read;
            closeEntry();
            e = (JarEntry) super.getNextEntry();
        }
        first = e;
    }

    public Manifest getManifest() {
        return man;
    }

    public ZipEntry getNextEntry() throws IOException {
        JarEntry e = first;
        if (e == null) e = (JarEntry) super.getNextEntry();
        first = null;
        if (verify && man != null && e != null && JarFile.isSignature(e.getName())) JarFile.stop("the signature of a JAR file");
        return e;
    }

    public JarEntry getNextJarEntry() throws IOException {
        return (JarEntry) getNextEntry();
    }

    public int read(byte[] b, int off, int len) throws IOException {
        return first == null ? super.read(b, off, len) : -1;
    }

    protected ZipEntry createZipEntry(String name) {
        JarEntry e = new JarEntry(name);
        if (man != null) e.attr = man.getAttributes(name);
        return e;
    }
}
