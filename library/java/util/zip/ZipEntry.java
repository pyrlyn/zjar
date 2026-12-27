package java.util.zip;

import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

public class ZipEntry implements ZipConstants, Cloneable {
    public static final int STORED = 0;
    public static final int DEFLATED = 8;

    String name;
    /** The time in the header, see `ZipBytes`, or -1. */
    long time = -1;
    FileTime modified, accessed, created;
    long crc = -1, size = -1, compressed = -1;
    int method = -1, flags;
    byte[] extra;
    String comment;

    public ZipEntry(String name) {
        Objects.requireNonNull(name, "name");
        if (name.length() > 0xFFFF) throw new IllegalArgumentException("entry name too long");
        this.name = name;
    }

    public ZipEntry(ZipEntry e) {
        Objects.requireNonNull(e, "entry");
        name = e.name;
        time = e.time;
        modified = e.modified;
        accessed = e.accessed;
        created = e.created;
        crc = e.crc;
        size = e.size;
        compressed = e.compressed;
        method = e.method;
        flags = e.flags;
        extra = e.extra;
        comment = e.comment;
    }

    public String getName() {
        return name;
    }

    public void setTime(long time) {
        this.time = ZipBytes.time(time);
        int year = LocalDateTime.ofInstant(Instant.ofEpochMilli(time), ZoneId.systemDefault()).getYear();
        // In these years the time in the header is enough.
        modified = year >= 1980 && year < 2100 ? null : FileTime.from(time, TimeUnit.MILLISECONDS);
    }

    public long getTime() {
        return modified != null ? modified.toMillis() : time != -1 ? ZipBytes.millis(time) : -1;
    }

    public void setTimeLocal(LocalDateTime time) {
        this.time = ZipBytes.time(time);
        if (time.getYear() >= 1980) this.time += (long) ((time.getSecond() & 1) * 1000 + time.getNano() / 1000000) << 32;
        modified = this.time != ZipBytes.OLD && time.getYear() <= 1980 + 127 ? null : FileTime.from(ZonedDateTime.of(time, ZoneId.systemDefault()).toInstant());
    }

    public LocalDateTime getTimeLocal() {
        return modified != null ? LocalDateTime.ofInstant(modified.toInstant(), ZoneId.systemDefault()) : ZipBytes.local(time);
    }

    public ZipEntry setLastModifiedTime(FileTime time) {
        modified = Objects.requireNonNull(time, "lastModifiedTime");
        this.time = ZipBytes.time(time.to(TimeUnit.MILLISECONDS));
        return this;
    }

    public FileTime getLastModifiedTime() {
        return modified != null ? modified : time == -1 ? null : FileTime.from(getTime(), TimeUnit.MILLISECONDS);
    }

    public ZipEntry setLastAccessTime(FileTime time) {
        accessed = Objects.requireNonNull(time, "lastAccessTime");
        return this;
    }

    public FileTime getLastAccessTime() {
        return accessed;
    }

    public ZipEntry setCreationTime(FileTime time) {
        created = Objects.requireNonNull(time, "creationTime");
        return this;
    }

    public FileTime getCreationTime() {
        return created;
    }

    public void setSize(long size) {
        if (size < 0) throw new IllegalArgumentException("invalid entry size");
        this.size = size;
    }

    public long getSize() {
        return size;
    }

    public long getCompressedSize() {
        return compressed;
    }

    public void setCompressedSize(long csize) {
        compressed = csize;
    }

    public void setCrc(long crc) {
        if (crc < 0 || crc > 0xFFFFFFFFL) throw new IllegalArgumentException("invalid entry crc-32");
        this.crc = crc;
    }

    public long getCrc() {
        return crc;
    }

    public void setMethod(int method) {
        if (method != STORED && method != DEFLATED) throw new IllegalArgumentException("invalid compression method");
        this.method = method;
    }

    public int getMethod() {
        return method;
    }

    public void setExtra(byte[] extra) {
        read(extra, false, true);
    }

    /** Takes the times out of the extra fields, and long sizes from a file, which stand there in another way before the entry than in the directory. */
    void read(byte[] extra, boolean sizes, boolean before) {
        if (extra == null) {
            this.extra = null;
            return;
        }
        if (extra.length > 0xFFFF) throw new IllegalArgumentException("invalid extra field length");
        int end = extra.length;
        for (int at = 0, next; at + 4 < end; at = next) {
            int field = ZipBytes.get2(extra, at), length = ZipBytes.get2(extra, at + 2);
            at += 4;
            next = at + length;
            if (next > end) break;
            if (field == ZipBytes.LONG_FIELD && sizes) {
                if (before) {
                    if (length < 16) continue;
                    size = ZipBytes.get(extra, at, 8);
                    compressed = ZipBytes.get(extra, at + 8, 8);
                } else {
                    if (size == ZipBytes.LONG) {
                        if (at + 8 > end) break;
                        size = ZipBytes.get(extra, at, 8);
                    }
                    if (compressed == ZipBytes.LONG) {
                        if (at + 16 > end) break;
                        compressed = ZipBytes.get(extra, at + 8, 8);
                    }
                }
            } else if (field == ZipBytes.WINDOWS_FIELD) {
                if (length < 32 || ZipBytes.get2(extra, at + 4) != 1 || ZipBytes.get2(extra, at + 6) != 24) continue;
                long time = ZipBytes.get(extra, at + 8, 8);
                if (time != ZipBytes.NO_TIME) modified = ZipBytes.windowsTime(time);
                time = ZipBytes.get(extra, at + 16, 8);
                if (time != ZipBytes.NO_TIME) accessed = ZipBytes.windowsTime(time);
                time = ZipBytes.get(extra, at + 24, 8);
                if (time != ZipBytes.NO_TIME) created = ZipBytes.windowsTime(time);
            } else if (field == ZipBytes.UNIX_FIELD) {
                int which = Byte.toUnsignedInt(extra[at]), from = at + 1;
                if ((which & 1) != 0 && from + 4 <= next) {
                    modified = ZipBytes.unixTime((int) ZipBytes.get(extra, from, 4));
                    from += 4;
                }
                if ((which & 2) != 0 && from + 4 <= next) {
                    accessed = ZipBytes.unixTime((int) ZipBytes.get(extra, from, 4));
                    from += 4;
                }
                if ((which & 4) != 0 && from + 4 <= next) created = ZipBytes.unixTime((int) ZipBytes.get(extra, from, 4));
            }
        }
        this.extra = extra;
    }

    public byte[] getExtra() {
        return extra;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public String getComment() {
        return comment;
    }

    public boolean isDirectory() {
        return name.endsWith("/");
    }

    public String toString() {
        return getName();
    }

    public int hashCode() {
        return name.hashCode();
    }

    public Object clone() {
        try {
            ZipEntry e = (ZipEntry) super.clone();
            e.extra = extra == null ? null : extra.clone();
            return e;
        } catch (CloneNotSupportedException e) {
            throw new InternalError(e);
        }
    }
}
