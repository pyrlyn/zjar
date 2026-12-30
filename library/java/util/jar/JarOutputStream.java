package java.util.jar;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class JarOutputStream extends ZipOutputStream {
    /** The field in the first entry of a JAR. */
    private static final int MARK = 0xCAFE;

    private boolean hasFirst;

    public JarOutputStream(OutputStream out, Manifest man) throws IOException {
        super(out);
        if (man == null) throw new NullPointerException("man");
        putNextEntry(new ZipEntry(JarFile.MANIFEST_NAME));
        OutputStream all = new BufferedOutputStream(this);
        man.write(all);
        all.flush();
        closeEntry();
    }

    public JarOutputStream(OutputStream out) throws IOException {
        super(out);
    }

    public void putNextEntry(ZipEntry ze) throws IOException {
        if (!hasFirst) {
            byte[] extra = ze.getExtra();
            if (extra == null || !hasMark(extra)) {
                byte[] all = new byte[4 + (extra == null ? 0 : extra.length)];
                all[0] = (byte) MARK;
                all[1] = (byte) (MARK >> 8);
                if (extra != null) System.arraycopy(extra, 0, all, 4, extra.length);
                ze.setExtra(all);
            }
            hasFirst = true;
        }
        super.putNextEntry(ze);
    }

    private static int get2(byte[] bytes, int at) {
        return bytes[at] & 0xFF | (bytes[at + 1] & 0xFF) << 8;
    }

    private static boolean hasMark(byte[] extra) {
        for (int at = 0; at + 4 <= extra.length; at += 4 + get2(extra, at + 2)) if (get2(extra, at) == MARK) return true;
        return false;
    }
}
