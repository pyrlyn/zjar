package java.util.zip;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** Reads the entries in their order, without the directory at the end. */
public class ZipInputStream extends InflaterInputStream implements ZipConstants {
    private final Charset charset;
    private final CRC32 crc = new CRC32();
    private final byte[] head = new byte[512];
    private ZipEntry entry;
    private long left;
    private boolean closed;
    private boolean entryEnded;

    public ZipInputStream(InputStream in) {
        this(in, StandardCharsets.UTF_8);
    }

    public ZipInputStream(InputStream in, Charset charset) {
        super(new PushbackInputStream(in, 512), new Inflater(true), 512);
        ownInflater = true;
        if (in == null) throw new NullPointerException("in is null");
        if (charset == null) throw new NullPointerException("charset is null");
        this.charset = charset;
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("Stream closed");
    }

    public ZipEntry getNextEntry() throws IOException {
        ensureOpen();
        if (entry != null) closeEntry();
        crc.reset();
        inf.reset();
        entry = readHead();
        if (entry == null) return null;
        if (entry.method == ZipEntry.STORED) left = entry.size;
        entryEnded = false;
        return entry;
    }

    public void closeEntry() throws IOException {
        ensureOpen();
        while (read(head, 0, head.length) != -1) {
        }
        entryEnded = true;
    }

    public int available() throws IOException {
        ensureOpen();
        return entryEnded ? 0 : 1;
    }

    public int read(byte[] b, int off, int len) throws IOException {
        ensureOpen();
        if (off < 0 || len < 0 || off > b.length - len) throw new IndexOutOfBoundsException();
        if (len == 0) return 0;
        if (entry == null) return -1;
        if (entry.method == ZipEntry.DEFLATED) {
            len = super.read(b, off, len);
            if (len == -1) {
                readEnd(entry);
                entryEnded = true;
                entry = null;
            } else {
                crc.update(b, off, len);
            }
            return len;
        }
        if (entry.method != ZipEntry.STORED) throw new ZipException("invalid compression method");
        if (left <= 0) {
            entryEnded = true;
            entry = null;
            return -1;
        }
        len = in.read(b, off, (int) Math.min(len, left));
        if (len == -1) throw new ZipException("unexpected EOF");
        crc.update(b, off, len);
        left -= len;
        if (left == 0 && entry.crc != crc.getValue()) throw wrongCrc("CRC", entry.crc, crc.getValue());
        return len;
    }

    static ZipException wrongCrc(String what, long expected, long got) {
        return new ZipException("invalid entry " + what + " (expected 0x" + Long.toHexString(expected) + " but got 0x" + Long.toHexString(got) + ")");
    }

    static ZipException wrongSize(String what, long expected, long got) {
        return new ZipException("invalid entry " + what + "size (expected " + expected + " but got " + got + " bytes)");
    }

    public long skip(long n) throws IOException {
        if (n < 0) throw new IllegalArgumentException("negative skip length");
        ensureOpen();
        int most = (int) Math.min(n, Integer.MAX_VALUE), total = 0;
        while (total < most) {
            int len = read(head, 0, Math.min(most - total, head.length));
            if (len == -1) {
                entryEnded = true;
                break;
            }
            total += len;
        }
        return total;
    }

    public void close() throws IOException {
        if (closed) return;
        super.close();
        closed = true;
    }

    private ZipEntry readHead() throws IOException {
        try {
            readFully(head, LOCHDR);
        } catch (EOFException e) {
            return null;
        }
        if (ZipBytes.get(head, 0, 4) != LOCSIG) return null;
        byte[] head = this.head.clone();
        int flags = ZipBytes.get2(head, LOCFLG);
        byte[] name = new byte[ZipBytes.get2(head, LOCNAM)];
        readFully(name, name.length);
        ZipEntry e = createZipEntry(ZipNames.text(name, (flags & 0x800) != 0 ? StandardCharsets.UTF_8 : charset));
        if ((flags & 1) != 0) throw new ZipException("encrypted ZIP entry not supported");
        e.flags = flags;
        e.method = ZipBytes.get2(head, LOCHOW);
        e.time = ZipBytes.get(head, LOCTIM, 4);
        if ((flags & 8) != 0) {
            if (e.method != ZipEntry.DEFLATED) throw new ZipException("only DEFLATED entries can have EXT descriptor");
        } else {
            e.crc = ZipBytes.get(head, LOCCRC, 4);
            e.compressed = ZipBytes.get(head, LOCSIZ, 4);
            e.size = ZipBytes.get(head, LOCLEN, 4);
        }
        int length = ZipBytes.get2(head, LOCEXT);
        if (length > 0) {
            byte[] extra = new byte[length];
            readFully(extra, length);
            e.read(extra, e.compressed == ZipBytes.LONG || e.size == ZipBytes.LONG, true);
        }
        return e;
    }

    protected ZipEntry createZipEntry(String name) {
        return new ZipEntry(name);
    }

    /** Reads the sizes that may follow the data, and checks them. */
    private void readEnd(ZipEntry e) throws IOException {
        int more = inf.getRemaining();
        if (more > 0) ((PushbackInputStream) in).unread(buf, len - more, more);
        if ((e.flags & 8) != 0) {
            int size = inf.getBytesWritten() > ZipBytes.LONG || inf.getBytesRead() > ZipBytes.LONG ? 8 : 4;
            int all = 8 + 2 * size, at = 4;
            readFully(head, all);
            if (ZipBytes.get(head, 0, 4) != EXTSIG) {
                // The mark may be missing.
                at = 0;
                ((PushbackInputStream) in).unread(head, all - 4, 4);
            }
            e.crc = ZipBytes.get(head, at, 4);
            e.compressed = ZipBytes.get(head, at + 4, size);
            e.size = ZipBytes.get(head, at + 4 + size, size);
        }
        if (e.size != inf.getBytesWritten()) throw wrongSize("", e.size, inf.getBytesWritten());
        if (e.compressed != inf.getBytesRead()) throw wrongSize("compressed ", e.compressed, inf.getBytesRead());
        if (e.crc != crc.getValue()) throw wrongCrc("CRC", e.crc, crc.getValue());
    }

    private void readFully(byte[] b, int len) throws IOException {
        for (int off = 0; off < len;) {
            int n = in.read(b, off, len - off);
            if (n == -1) throw new EOFException();
            off += n;
        }
    }
}
