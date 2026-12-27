package java.util.zip;

import java.io.IOException;
import java.io.OutputStream;

/** RFC 1952. */
public class GZIPOutputStream extends DeflaterOutputStream {
    protected CRC32 crc = new CRC32();

    public GZIPOutputStream(OutputStream out, int size, boolean syncFlush) throws IOException {
        super(out, out == null ? null : new Deflater(Deflater.DEFAULT_COMPRESSION, true), size, syncFlush);
        ownDeflater = true;
        out.write(new byte[] {31, (byte) 139, 8, 0, 0, 0, 0, 0, 0, -1});
    }

    public GZIPOutputStream(OutputStream out, int size) throws IOException {
        this(out, size, false);
    }

    public GZIPOutputStream(OutputStream out) throws IOException {
        this(out, 512, false);
    }

    public GZIPOutputStream(OutputStream out, boolean syncFlush) throws IOException {
        this(out, 512, syncFlush);
    }

    public synchronized void write(byte[] buf, int off, int len) throws IOException {
        super.write(buf, off, len);
        crc.update(buf, off, len);
    }

    public void finish() throws IOException {
        if (def.finished()) return;
        def.finish();
        while (!def.finished()) {
            int len = def.deflate(buf, 0, buf.length);
            if (def.finished() && len <= buf.length - 8) {
                end(buf, len);
                out.write(buf, 0, len + 8);
                return;
            }
            if (len > 0) out.write(buf, 0, len);
        }
        byte[] end = new byte[8];
        end(end, 0);
        out.write(end);
    }

    private void end(byte[] to, int at) {
        ZipBytes.put(to, at, 4, crc.getValue());
        ZipBytes.put(to, at + 4, 4, def.getTotalIn());
    }
}
