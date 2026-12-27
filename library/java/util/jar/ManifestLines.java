package java.util.jar;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** The lines of a manifest. Java ignores a last line that does not end. */
final class ManifestLines {
    /** With the end of the line. */
    private static final int MOST = 512;

    private final InputStream in;
    private byte[] bytes = new byte[8192];
    private int count, start, next, number;
    /** Of the line, without its end. */
    int length;

    ManifestLines(InputStream in) throws IOException {
        this.in = in;
        while (true) {
            int n = this.in.read(bytes, count, bytes.length - count);
            if (n < 0) return;
            count += n;
            if (count == bytes.length) bytes = Arrays.copyOf(bytes, count * 2);
        }
    }

    boolean next() throws IOException {
        int end = Math.min(count, next + MOST), at = next;
        while (at < end && bytes[at] != '\n' && bytes[at] != '\r') at++;
        if (at == count && at - next < MOST) return false;
        number++;
        if (at == end) throw error("line too long");
        start = next;
        length = at - start;
        next = at + (bytes[at] == '\r' && at + 1 < end && bytes[at + 1] == '\n' ? 2 : 1);
        return true;
    }

    byte at(int index) {
        return bytes[start + index];
    }

    boolean startsWithSpace() {
        return length > 0 && at(0) == ' ';
    }

    String text(int from, int to) {
        return new String(bytes, start + from, to - from, StandardCharsets.UTF_8);
    }

    /** The rest of this line and the lines after it that go on with it. Null if the last of these does not end. */
    String textWithNext(int from) throws IOException {
        if (next == count || bytes[next] != ' ') return text(from, length);
        byte[] all = Arrays.copyOfRange(bytes, start + from, start + length);
        while (next < count && bytes[next] == ' ') {
            if (!next()) return null;
            int size = all.length;
            all = Arrays.copyOf(all, size + length - 1);
            System.arraycopy(bytes, start + 1, all, size, length - 1);
        }
        return new String(all, StandardCharsets.UTF_8);
    }

    IOException error(String what) {
        return new IOException(what + " (line " + number + ")");
    }
}
