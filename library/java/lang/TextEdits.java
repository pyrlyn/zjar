package java.lang;

import java.util.Objects;
import java.util.function.Function;

/** Methods of {@code String} about lines and escapes. It calls them. */
final class TextEdits {
    private TextEdits() {
    }

    static Object transform(String text, Function<String, Object> f) {
        return f.apply(text);
    }

    static String indent(String text, int n) {
        if (text.isEmpty()) return "";
        String spaces = n > 0 ? " ".repeat(n) : "";
        StringBuilder out = new StringBuilder(text.length() + spaces.length() + 1);
        for (int start = 0; start < text.length();) {
            int end = endOfLine(text, start);
            int from = start;
            // The smallest number has no positive one.
            while (n < 0 && from < end && (long) from - start < -(long) n && Character.isWhitespace(text.charAt(from))) from++;
            out.append(spaces).append(text, from, end).append('\n');
            start = afterEnd(text, end);
        }
        return out.toString();
    }

    /** A text that ends with the end of a line has an empty line after it, which counts for the indentation. */
    static String stripIndent(String text) {
        int length = text.length();
        if (length == 0) return "";
        boolean ends = isEnd(text.charAt(length - 1));
        int least = ends ? 0 : Integer.MAX_VALUE;
        for (int start = 0; start < length && !ends;) {
            int end = endOfLine(text, start);
            int first = start;
            while (first < end && Character.isWhitespace(text.charAt(first))) first++;
            int next = afterEnd(text, end);
            if (first < end || next == length) least = Math.min(least, first - start);
            start = next;
        }
        StringBuilder out = new StringBuilder(length);
        for (int start = 0; start < length;) {
            int end = endOfLine(text, start);
            int next = afterEnd(text, end);
            int last = end;
            while (last > start && Character.isWhitespace(text.charAt(last - 1))) last--;
            if (last > start) out.append(text, start + least, last);
            if (next < length || ends) out.append('\n');
            start = next;
        }
        return out.toString();
    }

    private static boolean isEnd(char c) {
        return c == '\n' || c == '\r';
    }

    private static int endOfLine(String text, int from) {
        int at = from;
        while (at < text.length() && !isEnd(text.charAt(at))) at++;
        return at;
    }

    private static int afterEnd(String text, int end) {
        if (end == text.length()) return end;
        return text.charAt(end) == '\r' && end + 1 < text.length() && text.charAt(end + 1) == '\n' ? end + 2 : end + 1;
    }

    static String translateEscapes(String text) {
        if (text.indexOf('\\') < 0) return text;
        StringBuilder out = new StringBuilder(text.length());
        int length = text.length();
        for (int at = 0; at < length;) {
            char c = text.charAt(at++);
            if (c != '\\') {
                out.append(c);
                continue;
            }
            c = at < length ? text.charAt(at++) : 0;
            switch (c) {
                case 'b' -> out.append('\b');
                case 'f' -> out.append('\f');
                case 'n' -> out.append('\n');
                case 'r' -> out.append('\r');
                case 's' -> out.append(' ');
                case 't' -> out.append('\t');
                case '\'', '"', '\\' -> out.append(c);
                case '\n' -> {
                }
                case '\r' -> {
                    if (at < length && text.charAt(at) == '\n') at++;
                }
                case '0', '1', '2', '3', '4', '5', '6', '7' -> {
                    int end = Math.min(length, at + (c <= '3' ? 2 : 1));
                    int code = c - '0';
                    while (at < end && text.charAt(at) >= '0' && text.charAt(at) <= '7') code = code * 8 + text.charAt(at++) - '0';
                    out.append((char) code);
                }
                default -> throw new IllegalArgumentException(String.format("Invalid escape sequence: \\%c \\\\u%04X", c, (int) c));
            }
        }
        return out.toString();
    }

    /** The low byte of each character. */
    static void getBytes(String text, int srcBegin, int srcEnd, byte[] dst, int dstBegin) {
        int length = text.length();
        if (srcBegin < 0 || srcBegin > srcEnd || srcEnd > length) throw new StringIndexOutOfBoundsException("begin " + srcBegin + ", end " + srcEnd + ", length " + length);
        Objects.requireNonNull(dst);
        int count = srcEnd - srcBegin;
        if (dstBegin < 0 || dstBegin > dst.length - count) throw new StringIndexOutOfBoundsException("offset " + dstBegin + ", count " + count + ", length " + dst.length);
        for (int i = 0; i < count; i++) dst[dstBegin + i] = (byte) text.charAt(srcBegin + i);
    }
}
