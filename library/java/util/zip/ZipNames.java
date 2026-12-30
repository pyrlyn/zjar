package java.util.zip;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnmappableCharacterException;

/** Names and comments in a ZIP file. What cannot be said in the character set is refused, not replaced. */
final class ZipNames {
    private ZipNames() {
    }

    static byte[] bytes(String text, Charset charset) {
        if (charset != StandardCharsets.UTF_8) {
            try {
                ByteBuffer bytes = charset.newEncoder().encode(CharBuffer.wrap(text));
                byte[] result = new byte[bytes.remaining()];
                bytes.get(result);
                return result;
            } catch (CharacterCodingException e) {
                throw new IllegalArgumentException(e);
            }
        }
        for (int at = 0; at < text.length(); at++) {
            char c = text.charAt(at);
            if (!Character.isSurrogate(c)) continue;
            if (Character.isLowSurrogate(c) || at + 1 == text.length() || !Character.isLowSurrogate(text.charAt(at + 1)))
                throw new IllegalArgumentException(malformed(at, 1), new UnmappableCharacterException(1));
            at++;
        }
        return text.getBytes(charset);
    }

    static String text(byte[] bytes, Charset charset) {
        if (charset != StandardCharsets.UTF_8) {
            try {
                return charset.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            } catch (CharacterCodingException e) {
                throw new IllegalArgumentException(e);
            }
        }
        for (int at = 0; at < bytes.length;) at += check(bytes, at);
        return new String(bytes, charset);
    }

    /** Returns the size of the character. Where Java says the place after the wrong byte, this does too. */
    private static int check(byte[] b, int at) {
        int first = b[at] & 255, left = b.length - at;
        if (first < 0x80) return 1;
        if (first >= 0xC2 && first < 0xE0) {
            if (left < 2 || !follows(b[at + 1])) throw wrong(at + 1, 1);
            return 2;
        }
        if (first >= 0xE0 && first < 0xF0) {
            boolean two = left > 1 && follows(b[at + 1]) && (first != 0xE0 || (b[at + 1] & 255) >= 0xA0);
            if (left < 3) throw left == 2 && !two ? wrong(at, 2) : wrong(at + 1, 1);
            if (!two || !follows(b[at + 2]) || first == 0xED && (b[at + 1] & 255) >= 0xA0) throw wrong(at, 3);
            return 3;
        }
        if (first < 0xF0 || first >= 0xF8) throw wrong(at, 1);
        if (left < 4) throw wrong(at, 1);
        int second = b[at + 1] & 255;
        if (!follows(b[at + 1]) || !follows(b[at + 2]) || !follows(b[at + 3]) || first == 0xF0 && second < 0x90 || first == 0xF4 && second >= 0x90 || first > 0xF4)
            throw wrong(at, 4);
        return 4;
    }

    private static boolean follows(byte b) {
        return b < -64;
    }

    private static IllegalArgumentException wrong(int at, int length) {
        return new IllegalArgumentException(malformed(at, length), new MalformedInputException(length));
    }

    private static String malformed(int at, int length) {
        return "malformed input off : " + at + ", length : " + length;
    }
}
