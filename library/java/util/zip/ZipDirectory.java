package java.util.zip;

import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Arrays;

/** The directory at the end of a ZIP file, and the file. */
final class ZipDirectory implements ZipConstants {
    /** The end of a directory with long numbers, and what says where that is. */
    private static final long LONG_END = 0x06064b50, LONG_PLACE = 0x07064b50;
    private static final int LONG_END_SIZE = 56, LONG_PLACE_SIZE = 20, MOST_COMMENT = 0xFFFF;

    private final RandomAccessFile file;
    private final Charset charset;
    private final long length;
    private int limit;
    private byte[] bytes, comment = new byte[0];
    /** Where the first entry is, which is not 0 if something stands before the ZIP file. */
    private long first;
    /** Where the entries stand in `bytes`. */
    int[] places = new int[0];
    int count;
    private final HashMap<String, Integer> names = new HashMap<>();
    boolean closed;

    ZipDirectory(File path, Charset charset) throws IOException {
        this.charset = charset;
        java.nio.file.Files.readAttributes(path.toPath(), java.nio.file.attribute.BasicFileAttributes.class);
        file = new RandomAccessFile(path, "r");
        length = file.length();
        boolean read = false;
        try {
            read();
            read = true;
        } finally {
            if (!read) file.close();
        }
    }

    /** Reads what is there, and returns how much. */
    synchronized int read(byte[] b, int off, int len, long at) throws IOException {
        file.seek(at);
        return file.read(b, off, len);
    }

    void readFully(byte[] b, int len, long at) throws IOException {
        int done = 0;
        while (done < len) {
            int n = at < 0 ? -1 : read(b, done, len - done, at + done);
            if (n < 0) throw new EOFException();
            done += n;
        }
    }

    private static ZipException wrong(String what) {
        return new ZipException(what);
    }

    private void read() throws IOException {
        if (length == 0) throw wrong("zip file is empty");
        long least = Math.max(0, length - ENDHDR - MOST_COMMENT);
        byte[] tail = new byte[(int) (length - least)];
        readFully(tail, tail.length, least);
        for (int at = tail.length - ENDHDR; at >= 0; at--) {
            if (ZipBytes.get(tail, at, 4) != ENDSIG) continue;
            long place = least + at, size = ZipBytes.get(tail, at + ENDSIZ, 4), from = ZipBytes.get(tail, at + ENDOFF, 4);
            int said = ZipBytes.get2(tail, at + ENDCOM);
            if (at + ENDHDR + said != tail.length) {
                // There is more after the comment, or less, or this is not the end but part of a comment.
                long directory = place - size, start = directory - from;
                if (directory < 0 || start < 0 || mark(start) != LOCSIG || mark(directory) != CENSIG) continue;
            }
            if (at + ENDHDR + said > tail.length) throw new EOFException();
            comment = Arrays.copyOfRange(tail, at + ENDHDR, at + ENDHDR + said);
            readFrom(place, size, from, ZipBytes.get2(tail, at + ENDTOT));
            return;
        }
        throw wrong("zip END header not found");
    }

    private long mark(long at) throws IOException {
        byte[] b = new byte[4];
        readFully(b, 4, at);
        return ZipBytes.get(b, 0, 4);
    }

    private void readFrom(long place, long size, long from, long entries) throws IOException {
        long end = place;
        try {
            byte[] b = new byte[LONG_END_SIZE];
            if (place >= LONG_PLACE_SIZE) {
                readFully(b, LONG_PLACE_SIZE, place - LONG_PLACE_SIZE);
                if (ZipBytes.get(b, 0, 4) == LONG_PLACE) {
                    long at = ZipBytes.get(b, 8, 8);
                    readFully(b, LONG_END_SIZE, at);
                    long longSize = ZipBytes.get(b, 40, 8), longFrom = ZipBytes.get(b, 48, 8), longEntries = ZipBytes.get(b, 32, 8);
                    if (ZipBytes.get(b, 0, 4) == LONG_END && (longSize == size || size == ZipBytes.LONG) && (longFrom == from || from == ZipBytes.LONG)
                        && (longEntries == entries || entries == 0xFFFF)) {
                        size = longSize;
                        from = longFrom;
                        entries = longEntries;
                        end = at;
                    }
                }
            }
        } catch (IOException e) {
            // Then the numbers are not long.
        }
        if (end == 0) return;
        if (size > end) throw wrong("invalid END header (bad central directory size)");
        first = end - size - from;
        if (first < 0) throw wrong("invalid END header (bad central directory offset)");
        if (entries < 0 || entries > size / CENHDR) throw wrong("invalid END header (total entries count too large)");
        // Java's checks see the header after the directory too.
        bytes = new byte[(int) size + ENDHDR];
        limit = (int) size;
        try {
            readFully(bytes, bytes.length, end - size);
        } catch (EOFException e) {
            throw wrong("read CEN tables failed");
        }
        places = new int[(int) entries];
        int at = 0;
        while (at + CENHDR <= limit) {
            if (count == places.length) places = Arrays.copyOf(places, count * 2 + 1);
            names.put(check(at), at);
            places[count++] = at;
            at = commentAt(at) + ZipBytes.get2(bytes, at + CENCOM);
        }
        if (at != limit) throw wrong("invalid CEN header (bad header size)");
    }

    /** Returns the name of the entry. */
    private String check(int at) throws ZipException {
        if (ZipBytes.get(bytes, at, 4) != CENSIG) throw wrong("invalid CEN header (bad signature)");
        if ((ZipBytes.get2(bytes, at + CENFLG) & 1) != 0) throw wrong("invalid CEN header (encrypted entry)");
        int method = ZipBytes.get2(bytes, at + CENHOW);
        if (method != ZipEntry.STORED && method != ZipEntry.DEFLATED) throw wrong("invalid CEN header (bad compression method: " + method + ")");
        if (extraAt(at) > limit) throw wrong("invalid CEN header (bad header size)");
        if (commentAt(at) > bytes.length) throw wrong("Invalid CEN header (extra data field size too long)");
        checkExtra(at);
        int comment = commentAt(at), end = comment + ZipBytes.get2(bytes, at + CENCOM);
        if (end <= bytes.length) {
            try {
                text(at, comment, end);
                return text(at, at + CENHDR, extraAt(at));
            } catch (IllegalArgumentException e) {
                // Not a text in this character set.
            }
        }
        throw wrong("invalid CEN header (bad entry name or comment)");
    }

    /** The fields must end where the header says. */
    private void checkExtra(int at) throws ZipException {
        for (int from = extraAt(at), end = commentAt(at); from + 4 <= end;) {
            int field = ZipBytes.get2(bytes, from), length = ZipBytes.get2(bytes, from + 2);
            from += 4;
            if (from + length > end) throw wrong("Invalid CEN header (invalid extra data field size for tag: 0x" + String.format("%04x", field) + " at " + at + ")");
            if (field == ZipBytes.LONG_FIELD) checkLong(at, from, length);
            from += length;
        }
    }

    private void checkLong(int at, int from, int length) throws ZipException {
        boolean size = ZipBytes.get(bytes, at + CENLEN, 4) == ZipBytes.LONG, compressed = ZipBytes.get(bytes, at + CENSIZ, 4) == ZipBytes.LONG;
        if (length == 0 ? size || compressed : length != 8 && length != 16 && length != 24 && length != 28)
            throw wrong("Invalid CEN header (invalid zip64 extra data field size)");
        checkLong(size, from, length, 8, "size");
        checkLong(compressed, from, length, 16, "compressed size");
        checkLong(ZipBytes.get(bytes, at + CENOFF, 4) == ZipBytes.LONG, from, length, 24, "LOC OFFSET");
    }

    private void checkLong(boolean needed, int from, int length, int size, String what) throws ZipException {
        if (needed && length >= size && ZipBytes.get(bytes, from + size - 8, 8) < 0) throw wrong("Invalid zip64 extra block " + what + " value");
    }

    private int extraAt(int at) {
        return at + CENHDR + ZipBytes.get2(bytes, at + CENNAM);
    }

    private int commentAt(int at) {
        return extraAt(at) + ZipBytes.get2(bytes, at + CENEXT);
    }

    private String text(int at, int from, int to) {
        return ZipNames.text(Arrays.copyOfRange(bytes, from, to), (ZipBytes.get2(bytes, at + CENFLG) & 0x800) != 0 ? StandardCharsets.UTF_8 : charset);
    }

    String comment() {
        return comment.length == 0 ? null : ZipNames.text(comment, charset);
    }

    /** Where the entry stands, or -1. A directory is also found without the slash. */
    int find(String name, boolean slash) {
        Integer at = names.get(name);
        if (at == null && slash) at = names.get(name + "/");
        return at == null ? -1 : at;
    }

    ZipEntry entry(int at) {
        ZipEntry e = new ZipEntry(text(at, at + CENHDR, extraAt(at)));
        e.flags = ZipBytes.get2(bytes, at + CENFLG);
        e.time = ZipBytes.get(bytes, at + CENTIM, 4);
        e.crc = ZipBytes.get(bytes, at + CENCRC, 4);
        e.size = ZipBytes.get(bytes, at + CENLEN, 4);
        e.compressed = ZipBytes.get(bytes, at + CENSIZ, 4);
        e.method = ZipBytes.get2(bytes, at + CENHOW);
        int extra = extraAt(at), comment = commentAt(at), length = ZipBytes.get2(bytes, at + CENCOM);
        if (comment > extra) e.read(Arrays.copyOfRange(bytes, extra, comment), true, false);
        if (length > 0) e.comment = text(at, comment, comment + length);
        return e;
    }

    /** The size, the compressed size and where the header stands in the file. Of the long numbers only those are there that are needed. */
    long[] numbers(int at) {
        long[] numbers = {ZipBytes.get(bytes, at + CENLEN, 4), ZipBytes.get(bytes, at + CENSIZ, 4), ZipBytes.get(bytes, at + CENOFF, 4)};
        for (int from = extraAt(at), end = commentAt(at), next; from + 4 < end; from = next) {
            int length = ZipBytes.get2(bytes, from + 2), field = from + 4;
            next = field + length;
            if (next > end) break;
            if (ZipBytes.get2(bytes, from) != ZipBytes.LONG_FIELD) continue;
            for (int i = 0; i < 3 && (numbers[i] != ZipBytes.LONG || field + 8 <= next); i++) {
                if (numbers[i] != ZipBytes.LONG) continue;
                numbers[i] = ZipBytes.get(bytes, field, 8);
                field += 8;
            }
        }
        numbers[2] += first;
        return numbers;
    }

    synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        file.close();
    }
}
