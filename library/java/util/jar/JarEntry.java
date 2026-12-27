package java.util.jar;

import java.io.IOException;
import java.util.zip.ZipEntry;

/** Without the certificates of a signed file. */
public class JarEntry extends ZipEntry {
    Attributes attr;

    public JarEntry(String name) {
        super(name);
    }

    public JarEntry(ZipEntry ze) {
        super(ze);
    }

    public JarEntry(JarEntry je) {
        this((ZipEntry) je);
        attr = je.attr;
    }

    public Attributes getAttributes() throws IOException {
        return attr;
    }

    public String getRealName() {
        return super.getName();
    }
}
