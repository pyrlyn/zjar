package sun.net.www.protocol.http;

import java.io.IOException;
import java.io.InputStream;
import java.net.ProtocolException;
import sun.net.www.Fields;

/** Reads what stands before the data of an answer. */
final class Head {
    /** Of all fields of an answer, so that no server can fill the memory. */
    private static final int MOST = 384 * 1024;

    private Head() {}

    /** Without its end; null if nothing comes. */
    static String line(InputStream in) throws IOException {
        StringBuilder line = new StringBuilder();
        int b = in.read();
        if (b < 0) return null;
        for (; b >= 0 && b != '\n'; b = in.read()) {
            if (line.length() == MOST) throw new ProtocolException("Header size too big: more than " + MOST);
            line.append((char) b);
        }
        int end = line.length();
        if (end > 0 && line.charAt(end - 1) == '\r') line.setLength(end - 1);
        return line.toString();
    }

    /** Up to an empty line. One that begins with a space goes on with the line before. */
    static void fields(InputStream in, Fields to) throws IOException {
        String before = null;
        int size = 0;
        for (String line = line(in); line != null && !line.isEmpty(); line = line(in)) {
            size += line.length();
            if (size > MOST) throw new ProtocolException("Header size too big: more than " + MOST);
            line = line.replace('\t', ' ');
            if (before != null && line.charAt(0) == ' ') {
                before += " " + line.trim();
                continue;
            }
            if (before != null) add(before, to);
            before = line;
        }
        if (before != null) add(before, to);
    }

    /** A line without a proper name is kept without one. */
    private static void add(String line, Fields to) {
        int colon = line.indexOf(':');
        int space = line.indexOf(' ');
        if (colon <= 0 || space >= 0 && space < colon) to.add(null, line.trim());
        else to.add(line.substring(0, colon), line.substring(colon + 1).trim());
    }
}
