package java.util.zip;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;

public class ZipOutputStream extends DeflaterOutputStream implements ZipConstants {
    public static final int STORED = ZipEntry.STORED;
    public static final int DEFLATED = ZipEntry.DEFLATED;

    private final Charset charset;
    private final CRC32 crc = new CRC32();
    private final ArrayList<Placed> entries = new ArrayList<>();
    private final HashSet<String> names = new HashSet<>();
    private Placed current;
    /** How much is written, and where the data of the entry starts. */
    private long written, start;
    private byte[] comment;
    private int method = DEFLATED;
    private boolean finished, closed;

    /** An entry, and where it stands. */
    private static final class Placed {
        final ZipEntry entry;
        final long at;

        Placed(ZipEntry entry, long at) {
            this.entry = entry;
            this.at = at;
        }
    }

    public ZipOutputStream(OutputStream out) {
        this(out, StandardCharsets.UTF_8);
    }

    public ZipOutputStream(OutputStream out, Charset charset) {
        super(out, out == null ? null : new Deflater(Deflater.DEFAULT_COMPRESSION, true));
        if (charset == null) throw new NullPointerException("charset is null");
        this.charset = charset;
        ownDeflater = true;
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("Stream closed");
    }

    public void setComment(String comment) {
        byte[] bytes = null;
        if (comment != null) {
            bytes = ZipNames.bytes(comment, charset);
            if (bytes.length > 0xFFFF) throw new IllegalArgumentException("ZIP file comment too long.");
        }
        this.comment = bytes;
    }

    public void setMethod(int method) {
        if (method != DEFLATED && method != STORED) throw new IllegalArgumentException("invalid compression method");
        this.method = method;
    }

    public void setLevel(int level) {
        def.setLevel(level);
    }

    public void putNextEntry(ZipEntry e) throws IOException {
        ensureOpen();
        if (current != null) closeEntry();
        if (e.time == -1) e.setTime(System.currentTimeMillis());
        if (e.method == -1) e.method = method;
        e.flags = 0;
        if (e.method == DEFLATED) {
            if (e.size == -1 || e.compressed == -1 || e.crc == -1) e.flags = 8;
        } else if (e.method == STORED) {
            if (e.size == -1) e.size = e.compressed;
            else if (e.compressed == -1) e.compressed = e.size;
            else if (e.size != e.compressed) throw new ZipException("STORED entry where compressed != uncompressed size");
            if (e.size == -1 || e.crc == -1) throw new ZipException("STORED entry missing size, compressed size, or crc-32");
        } else {
            throw new ZipException("unsupported compression method");
        }
        if (!names.add(e.name)) throw new ZipException("duplicate entry: " + e.name);
        if (charset.equals(StandardCharsets.UTF_8)) e.flags |= 0x800;
        current = new Placed(e, written);
        entries.add(current);
        writeHead(current, false);
        start = written;
    }

    public void closeEntry() throws IOException {
        ensureOpen();
        if (current == null) return;
        ZipEntry e = current.entry;
        if (e.method == DEFLATED) {
            def.finish();
            while (!def.finished()) deflate();
            if ((e.flags & 8) == 0) {
                if (e.size != def.getBytesRead()) throw ZipInputStream.wrongSize("", e.size, def.getBytesRead());
                if (e.compressed != def.getBytesWritten()) throw ZipInputStream.wrongSize("compressed ", e.compressed, def.getBytesWritten());
                if (e.crc != crc.getValue()) throw ZipInputStream.wrongCrc("CRC-32", e.crc, crc.getValue());
            } else {
                e.size = def.getBytesRead();
                e.compressed = def.getBytesWritten();
                e.crc = crc.getValue();
                write(EXTSIG, 4);
                write(e.crc, 4);
                int size = e.size >= ZipBytes.LONG || e.compressed >= ZipBytes.LONG ? 8 : 4;
                write(e.compressed, size);
                write(e.size, size);
            }
            def.reset();
            written += e.compressed;
        } else {
            if (e.size != written - start) throw ZipInputStream.wrongSize("", e.size, written - start);
            if (e.crc != crc.getValue()) throw ZipInputStream.wrongCrc("crc-32", e.crc, crc.getValue());
        }
        crc.reset();
        current = null;
    }

    public synchronized void write(byte[] b, int off, int len) throws IOException {
        ensureOpen();
        if (off < 0 || len < 0 || off > b.length - len) throw new IndexOutOfBoundsException();
        if (len == 0) return;
        if (current == null) throw new ZipException("no current ZIP entry");
        if (current.entry.method == DEFLATED) {
            super.write(b, off, len);
        } else {
            written += len;
            if (written - start > current.entry.size) throw new ZipException("attempt to write past end of STORED entry");
            out.write(b, off, len);
        }
        crc.update(b, off, len);
    }

    public void finish() throws IOException {
        ensureOpen();
        if (finished) return;
        if (current != null) closeEntry();
        long from = written;
        for (Placed entry : entries) writeHead(entry, true);
        writeEnd(from, written - from);
        finished = true;
    }

    public void close() throws IOException {
        if (closed) return;
        super.close();
        closed = true;
    }

    /** Writes the header before the data, or that in the directory. */
    private void writeHead(Placed placed, boolean directory) throws IOException {
        ZipEntry e = placed.entry;
        boolean later = !directory && (e.flags & 8) != 0;
        boolean longSize = !later && e.size >= ZipBytes.LONG, longCompressed = !later && e.compressed >= ZipBytes.LONG, longPlace = directory && placed.at >= ZipBytes.LONG;
        // Before the data both sizes are long, or none.
        if (!directory) longSize = longCompressed = longSize || longCompressed;
        int longs = 8 * ((longSize ? 1 : 0) + (longCompressed ? 1 : 0) + (longPlace ? 1 : 0));
        int version = longs > 0 ? 45 : e.method == STORED ? 10 : 20;
        write(directory ? CENSIG : LOCSIG, 4);
        if (directory) write(version, 2);
        write(version, 2);
        write(e.flags, 2);
        write(e.method, 2);
        write(e.time, 4);
        write(later ? 0 : e.crc, 4);
        write(later ? 0 : longCompressed ? ZipBytes.LONG : e.compressed, 4);
        write(later ? 0 : longSize ? ZipBytes.LONG : e.size, 4);
        byte[] name = ZipNames.bytes(e.name, charset);
        write(name.length, 2);
        long modified = seconds(e.modified), accessed = seconds(e.accessed), created = seconds(e.created);
        int which = (e.modified != null ? 1 : 0) | (e.accessed != null ? 2 : 0) | (e.created != null ? 4 : 0);
        boolean windows = modified > Integer.MAX_VALUE || accessed > Integer.MAX_VALUE || created > Integer.MAX_VALUE;
        int times = directory ? which & 1 : Integer.bitCount(which);
        int extra = (longs > 0 ? longs + 4 : 0) + (which == 0 ? 0 : windows ? 36 : 5 + 4 * times) + sizeOf(e.extra);
        write(extra, 2);
        byte[] comment = null;
        if (directory) {
            if (e.comment != null) comment = ZipNames.bytes(e.comment, charset);
            write(comment == null ? 0 : Math.min(comment.length, 0xFFFF), 2);
            write(0, 2);
            write(0, 2);
            write(0, 4);
            write(longPlace ? ZipBytes.LONG : placed.at, 4);
        }
        write(name, 0, name.length, true);
        if (longs > 0) {
            write(ZipBytes.LONG_FIELD, 2);
            write(longs, 2);
            if (longSize) write(e.size, 8);
            if (longCompressed) write(e.compressed, 8);
            if (longPlace) write(placed.at, 8);
        }
        if (which != 0 && windows) {
            write(ZipBytes.WINDOWS_FIELD, 2);
            write(32, 2);
            write(0, 4);
            write(1, 2);
            write(24, 2);
            write(e.modified == null ? ZipBytes.NO_TIME : ZipBytes.windowsTime(e.modified), 8);
            write(e.accessed == null ? ZipBytes.NO_TIME : ZipBytes.windowsTime(e.accessed), 8);
            write(e.created == null ? ZipBytes.NO_TIME : ZipBytes.windowsTime(e.created), 8);
        } else if (which != 0) {
            write(ZipBytes.UNIX_FIELD, 2);
            write(1 + 4 * times, 2);
            write(which, 1);
            if ((which & 1) != 0) write(modified, 4);
            if (!directory && (which & 2) != 0) write(accessed, 4);
            if (!directory && (which & 4) != 0) write(created, 4);
        }
        writeExtra(e.extra);
        if (comment != null) write(comment, 0, Math.min(comment.length, 0xFFFF), true);
    }

    private static long seconds(java.nio.file.attribute.FileTime time) {
        return time == null ? 0 : ZipBytes.unixTime(time);
    }

    /** The fields that `writeHead` writes itself are left out. */
    private static boolean own(int field) {
        return field == ZipBytes.UNIX_FIELD || field == ZipBytes.LONG_FIELD;
    }

    private static int sizeOf(byte[] extra) {
        if (extra == null) return 0;
        int used = 0, at = 0;
        while (at + 4 <= extra.length) {
            int size = ZipBytes.get2(extra, at + 2);
            if (at + 4 + size > extra.length) break;
            if (!own(ZipBytes.get2(extra, at))) used += size + 4;
            at += size + 4;
        }
        return used + extra.length - at;
    }

    private void writeExtra(byte[] extra) throws IOException {
        if (extra == null) return;
        int at = 0;
        while (at + 4 <= extra.length) {
            int size = ZipBytes.get2(extra, at + 2);
            if (at + 4 + size > extra.length) break;
            if (!own(ZipBytes.get2(extra, at))) write(extra, at, size + 4, true);
            at += size + 4;
        }
        // What is no whole field stays as it is.
        write(extra, at, extra.length - at, true);
    }

    private void writeEnd(long from, long size) throws IOException {
        long count = entries.size();
        if (size >= ZipBytes.LONG || from >= ZipBytes.LONG || count >= 0xFFFF) {
            long at = written;
            write(0x06064b50, 4);
            write(44, 8);
            write(45, 2);
            write(45, 2);
            write(0, 4);
            write(0, 4);
            write(count, 8);
            write(count, 8);
            write(size, 8);
            write(from, 8);
            write(0x07064b50, 4);
            write(0, 4);
            write(at, 8);
            write(1, 4);
        }
        write(ENDSIG, 4);
        write(0, 4);
        write(Math.min(count, 0xFFFF), 2);
        write(Math.min(count, 0xFFFF), 2);
        write(Math.min(size, ZipBytes.LONG), 4);
        write(Math.min(from, ZipBytes.LONG), 4);
        write(comment == null ? 0 : comment.length, 2);
        if (comment != null) write(comment, 0, comment.length, true);
    }

    private void write(long value, int size) throws IOException {
        byte[] bytes = new byte[size];
        ZipBytes.put(bytes, 0, size, value);
        write(bytes, 0, size, true);
    }

    /** Writes what is no data of an entry. */
    private void write(byte[] b, int off, int len, boolean head) throws IOException {
        out.write(b, off, len);
        written += len;
    }
}
