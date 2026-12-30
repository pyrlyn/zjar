package java.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/** RFC 4648 and RFC 2045. */
public class Base64 {
    private static final int MIME_LINE = 76;
    private static final byte[] CRLF = {'\r', '\n'};

    private Base64() {
    }

    public static Encoder getEncoder() {
        return Encoder.BASIC;
    }

    public static Encoder getUrlEncoder() {
        return Encoder.URL;
    }

    public static Encoder getMimeEncoder() {
        return Encoder.MIME;
    }

    public static Encoder getMimeEncoder(int lineLength, byte[] lineSeparator) {
        Objects.requireNonNull(lineSeparator);
        for (byte b : lineSeparator) {
            if (Decoder.BASIC.values[b & 255] != -1) throw new IllegalArgumentException("Illegal base64 line separator character 0x" + Integer.toString(b, 16));
        }
        lineLength &= -4;
        return lineLength <= 0 ? Encoder.BASIC : new Encoder(false, lineSeparator, lineLength, true);
    }

    public static Decoder getDecoder() {
        return Decoder.BASIC;
    }

    public static Decoder getUrlDecoder() {
        return Decoder.URL;
    }

    public static Decoder getMimeDecoder() {
        return Decoder.MIME;
    }

    private static byte[] digits(boolean url) {
        String all = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789" + (url ? "-_" : "+/");
        return all.getBytes(StandardCharsets.ISO_8859_1);
    }

    public static class Encoder {
        static final Encoder BASIC = new Encoder(false, null, -1, true);
        static final Encoder URL = new Encoder(true, null, -1, true);
        static final Encoder MIME = new Encoder(false, CRLF, MIME_LINE, true);

        private final boolean url;
        private final byte[] digits;
        private final byte[] separator;
        private final int line;
        private final boolean padded;

        private Encoder(boolean url, byte[] separator, int line, boolean padded) {
            this.url = url;
            this.digits = digits(url);
            this.separator = separator;
            this.line = line;
            this.padded = padded;
        }

        /** The number of bytes that `count` ones become, or -1 when no array is as long. */
        private int length(int count) {
            long all = padded ? (count + 2L) / 3 * 4 : count / 3 * 4L + (count % 3 == 0 ? 0 : count % 3 + 1);
            if (line > 0 && all > 0) all += (all - 1) / line * separator.length;
            return all > Integer.MAX_VALUE ? -1 : (int) all;
        }

        private int lengthOrFail(int count) {
            int length = length(count);
            if (length < 0) throw new NegativeArraySizeException("Encoded size is too large");
            return length;
        }

        public byte[] encode(byte[] src) {
            byte[] dst = new byte[lengthOrFail(src.length)];
            encode(src, 0, src.length, dst);
            return dst;
        }

        public int encode(byte[] src, byte[] dst) {
            int length = length(src.length);
            if (length < 0 || dst.length < length) throw new IllegalArgumentException("Output byte array is too small for encoding all input bytes");
            encode(src, 0, src.length, dst);
            return length;
        }

        public String encodeToString(byte[] src) {
            return new String(encode(src), StandardCharsets.ISO_8859_1);
        }

        public ByteBuffer encode(ByteBuffer buffer) {
            byte[] dst = new byte[lengthOrFail(buffer.remaining())];
            byte[] src = new byte[buffer.remaining()];
            buffer.get(src);
            encode(src, 0, src.length, dst);
            return ByteBuffer.wrap(dst);
        }

        public OutputStream wrap(OutputStream os) {
            Objects.requireNonNull(os);
            return new EncodedOutput(os, digits, separator, line, padded);
        }

        public Encoder withoutPadding() {
            return padded ? new Encoder(url, separator, line, false) : this;
        }

        private void encode(byte[] src, int from, int end, byte[] dst) {
            int to = 0, column = 0;
            for (; from < end; from += 3) {
                if (column == line) {
                    for (byte b : separator) dst[to++] = b;
                    column = 0;
                }
                to = group(digits, src, from, Math.min(end - from, 3), dst, to, padded);
                column += 4;
            }
        }

        /** Writes the group of one to three bytes. */
        static int group(byte[] digits, byte[] src, int from, int count, byte[] dst, int to, boolean padded) {
            int bits = (src[from] & 255) << 16 | (count > 1 ? (src[from + 1] & 255) << 8 : 0) | (count > 2 ? src[from + 2] & 255 : 0);
            for (int i = 0; i < 4; i++) {
                if (i <= count) dst[to++] = digits[bits >> 18 - 6 * i & 63];
                else if (padded) dst[to++] = '=';
            }
            return to;
        }
    }

    public static class Decoder {
        static final Decoder BASIC = new Decoder(false, false);
        static final Decoder URL = new Decoder(true, false);
        static final Decoder MIME = new Decoder(false, true);

        /** Of each byte: its six bits, -2 for the padding and -1 for others. */
        final byte[] values = new byte[256];
        private final boolean mime;

        private Decoder(boolean url, boolean mime) {
            this.mime = mime;
            Arrays.fill(values, (byte) -1);
            byte[] digits = digits(url);
            for (int i = 0; i < 64; i++) values[digits[i]] = (byte) i;
            values['='] = -2;
        }

        public byte[] decode(byte[] src) {
            byte[] dst = new byte[length(src)];
            int length = decode(src, dst, dst.length);
            return length == dst.length ? dst : Arrays.copyOf(dst, length);
        }

        public byte[] decode(String src) {
            return decode(src.getBytes(StandardCharsets.ISO_8859_1));
        }

        public int decode(byte[] src, byte[] dst) {
            int length = length(src);
            if (dst.length < length) throw new IllegalArgumentException("Output byte array is too small for decoding all input bytes");
            return decode(src, dst, length);
        }

        public ByteBuffer decode(ByteBuffer buffer) {
            int start = buffer.position();
            try {
                byte[] src = new byte[buffer.remaining()];
                buffer.get(src);
                byte[] dst = new byte[length(src)];
                return ByteBuffer.wrap(dst, 0, decode(src, dst, dst.length));
            } catch (IllegalArgumentException e) {
                buffer.position(start);
                throw e;
            }
        }

        public InputStream wrap(InputStream is) {
            Objects.requireNonNull(is);
            return new DecodedInput(is, values, mime);
        }

        /** The most bytes that the text can become. */
        private int length(byte[] src) {
            int count = src.length, padding = 0;
            if (count == 0) return 0;
            if (count < 2) {
                if (mime) return 0;
                throw new IllegalArgumentException("Input byte[] should at least have 2 bytes for base64 bytes");
            }
            if (mime) {
                int others = 0;
                for (int i = 0; i < src.length; i++) {
                    if (src[i] == '=') {
                        others += src.length - i;
                        break;
                    }
                    if (values[src[i] & 255] == -1) others++;
                }
                count -= others;
            } else if (src[count - 1] == '=') {
                padding = src[count - 2] == '=' ? 2 : 1;
            }
            if (padding == 0 && (count & 3) != 0) padding = 4 - (count & 3);
            return (int) ((count + 3L) / 4 * 3) - padding;
        }

        private int decode(byte[] src, byte[] dst, int most) {
            int from = 0, to = 0, bits = 0, left = 18;
            while (from < src.length) {
                int b = src[from++], value = values[b & 255];
                if (value == -2) {
                    // The padding is one after three digits, or two after two of them.
                    if (left == 6 && (from == src.length || src[from++] != '=') || left == 18) throw new IllegalArgumentException("Input byte array has wrong 4-byte ending unit");
                    break;
                }
                if (value < 0) {
                    if (mime) continue;
                    throw new IllegalArgumentException("Illegal base64 character " + Integer.toString(b, 16));
                }
                bits |= value << left;
                left -= 6;
                if (left < 0) {
                    dst[to++] = (byte) (bits >> 16);
                    dst[to++] = (byte) (bits >> 8);
                    dst[to++] = (byte) bits;
                    left = 18;
                    bits = 0;
                }
            }
            if (left == 12) throw new IllegalArgumentException("Last unit does not have enough valid bits");
            if (left <= 6) dst[to++] = (byte) (bits >> 16);
            if (left == 0) dst[to++] = (byte) (bits >> 8);
            for (; from < src.length; from++) {
                if (!mime || values[src[from] & 255] >= 0) throw new IllegalArgumentException("Input byte array has incorrect ending byte at " + (mime ? from + 1 : from));
            }
            return to;
        }
    }

    private static final class EncodedOutput extends java.io.FilterOutputStream {
        private final byte[] digits;
        private final byte[] separator;
        private final int line;
        private final boolean padded;
        private final byte[] group = new byte[3];
        private final byte[] text = new byte[4];
        private final byte[] one = new byte[1];
        private int count;
        private int column;
        private boolean closed;

        EncodedOutput(OutputStream out, byte[] digits, byte[] separator, int line, boolean padded) {
            super(out);
            this.digits = digits;
            this.separator = separator;
            this.line = line;
            this.padded = padded;
        }

        public void write(int b) throws IOException {
            one[0] = (byte) b;
            write(one, 0, 1);
        }

        public void write(byte[] b, int off, int len) throws IOException {
            if (closed) throw new IOException("Stream is closed");
            if (off < 0 || len < 0 || len > b.length - off) throw new ArrayIndexOutOfBoundsException();
            for (; len > 0; len--) {
                group[count++] = b[off++];
                if (count == 3) writeGroup();
            }
        }

        private void writeGroup() throws IOException {
            if (column == line) {
                out.write(separator);
                column = 0;
            }
            out.write(text, 0, Encoder.group(digits, group, 0, count, text, 0, padded));
            column += 4;
            count = 0;
        }

        public void close() throws IOException {
            if (closed) return;
            closed = true;
            if (count > 0) writeGroup();
            out.close();
        }
    }

    private static final class DecodedInput extends InputStream {
        private final InputStream in;
        private final byte[] values;
        private final boolean mime;
        private final byte[] one = new byte[1];
        private int bits;
        private int left = 18;
        /** The bytes of `bits` that were not read yet. */
        private int ready;
        private boolean ended;
        private boolean closed;

        DecodedInput(InputStream in, byte[] values, boolean mime) {
            this.in = in;
            this.values = values;
            this.mime = mime;
        }

        public int read() throws IOException {
            return read(one, 0, 1) < 0 ? -1 : one[0] & 255;
        }

        public int read(byte[] b, int off, int len) throws IOException {
            if (closed) throw new IOException("Stream is closed");
            Objects.checkFromIndexSize(off, len, b.length);
            int start = off;
            while (len > 0) {
                if (ready == 0 && (ended || !fill())) break;
                b[off++] = (byte) (bits >> 16);
                bits <<= 8;
                len--;
                if (--ready == 0) bits = 0;
            }
            return off == start && len > 0 ? -1 : off - start;
        }

        /** Reads the next group. */
        private boolean fill() throws IOException {
            for (left = 18; left >= 0;) {
                int b = in.read();
                if (b < 0) {
                    ended = true;
                    if (left == 18) return false;
                    if (left == 12) throw new IOException("Base64 stream has one un-decoded dangling byte.");
                    break;
                }
                int value = values[b];
                if (value == -2) {
                    ended = true;
                    if (left == 18 || left == 12 || left == 6 && in.read() != '=') throw new IOException("Illegal base64 ending sequence:" + (left + 6));
                    break;
                }
                if (value < 0) {
                    if (mime) continue;
                    throw new IOException("Illegal base64 character 0x" + Integer.toString(b, 16));
                }
                bits |= value << left;
                left -= 6;
            }
            ready = left < 0 ? 3 : left == 0 ? 2 : 1;
            return true;
        }

        public int available() throws IOException {
            if (closed) throw new IOException("Stream is closed");
            return in.available();
        }

        public void close() throws IOException {
            if (closed) return;
            closed = true;
            in.close();
        }
    }
}
