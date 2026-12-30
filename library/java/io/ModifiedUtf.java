package java.io;

import java.util.Arrays;

/** Texts as `writeUTF` writes them: two bytes with the length, then up to three bytes for each char. */
final class ModifiedUtf {
    private ModifiedUtf() {}

    /** How many bytes it needs after those with the length. */
    static long size(String text) {
        int length = text.length();
        long size = 0;
        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            size += c != 0 && c < 0x80 ? 1 : c < 0x800 ? 2 : 3;
        }
        return size;
    }

    /** In `buffer` if that is not null and long enough. */
    static byte[] encode(String str, byte[] buffer) throws UTFDataFormatException {
        int length = str.length();
        long size = size(str);
        if (size > 65535) {
            String head = str.substring(0, 8);
            String tail = str.substring(length - 8);
            throw new UTFDataFormatException("encoded string (" + head + "..." + tail + ") too long: " + size + " bytes");
        }
        byte[] bytes = buffer != null && buffer.length >= size + 2 ? buffer : new byte[(int) size * (buffer == null ? 1 : 2) + 2];
        bytes[0] = (byte) (size >>> 8);
        bytes[1] = (byte) size;
        int at = 2;
        for (int i = 0; i < length; i++) {
            char c = str.charAt(i);
            if (c != 0 && c < 0x80) {
                bytes[at++] = (byte) c;
            } else if (c < 0x800) {
                bytes[at++] = (byte) (0xC0 | c >> 6);
                bytes[at++] = (byte) (0x80 | c & 0x3F);
            } else {
                bytes[at++] = (byte) (0xE0 | c >> 12);
                bytes[at++] = (byte) (0x80 | c >> 6 & 0x3F);
                bytes[at++] = (byte) (0x80 | c & 0x3F);
            }
        }
        return bytes;
    }

    static String read(DataInput in) throws IOException {
        int size = in.readUnsignedShort();
        byte[] bytes = new byte[size];
        in.readFully(bytes, 0, size);
        char[] text = new char[size];
        int length = 0;
        int at = 0;
        while (at < size) {
            int first = bytes[at] & 0xFF;
            int kind = first >> 4;
            int count = kind < 8 ? 1 : kind == 12 || kind == 13 ? 2 : kind == 14 ? 3 : 0;
            if (count == 0) throw around(at);
            at += count;
            if (at > size) throw new UTFDataFormatException("malformed input: partial character at end");
            for (int i = at - count + 1; i < at; i++) if ((bytes[i] & 0xC0) != 0x80) throw around(count == 2 ? at : at - 1);
            text[length++] = (char) switch (count) {
                case 1 -> first;
                case 2 -> (first & 0x1F) << 6 | bytes[at - 1] & 0x3F;
                default -> (first & 0x0F) << 12 | (bytes[at - 2] & 0x3F) << 6 | bytes[at - 1] & 0x3F;
            };
        }
        return new String(text, 0, length);
    }

    private static UTFDataFormatException around(int at) {
        return new UTFDataFormatException("malformed input around byte " + at);
    }
}
