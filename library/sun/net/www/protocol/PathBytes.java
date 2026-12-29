package sun.net.www.protocol;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;

/** What the escapes in the path of an address stand for. */
public final class PathBytes {
    private PathBytes() {}

    /** Every escape must be a byte of UTF-8. */
    public static String decode(String text) {
        int length = text.length();
        if (text.indexOf('%') < 0) return text;
        StringBuilder decoded = new StringBuilder(length);
        for (int i = 0; i < length; ) {
            if (text.charAt(i) != '%') {
                decoded.append(text.charAt(i++));
                continue;
            }
            ByteBuffer bytes = ByteBuffer.allocate((length - i) / 3 + 1);
            for (; i < length && text.charAt(i) == '%'; i += 3) {
                if (i + 3 > length) throw new IndexOutOfBoundsException();
                try {
                    bytes.put((byte) Integer.parseInt(text, i + 1, i + 3, 16));
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException();
                }
            }
            try {
                decoded.append(StandardCharsets.UTF_8.newDecoder().decode(bytes.flip()));
            } catch (CharacterCodingException e) {
                throw new IllegalArgumentException("Error decoding percent encoded characters");
            }
        }
        return decoded.toString();
    }
}
