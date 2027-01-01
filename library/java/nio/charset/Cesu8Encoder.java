package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Encodes CESU-8, which is UTF-8 with each half of a surrogate pair for itself. */
final class Cesu8Encoder extends CharsetEncoder {
    Cesu8Encoder(Charset charset) {
        super(charset, 1.1f, 3);
    }

    @Override
    public boolean canEncode(char c) {
        return !Character.isSurrogate(c);
    }

    @Override
    protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
        while (in.hasRemaining()) {
            int at = in.position();
            char c = in.get(at);
            int units = 1;
            if (Character.isSurrogate(c)) {
                CoderResult wrong = SingleEncoder.wrong(c, in, at, in.limit());
                if (!wrong.isUnmappable()) return wrong;
                units = 2;
            }
            int size = c < 0x80 ? 1 : c < 0x800 ? 2 : 3 * units;
            if (out.remaining() < size) return CoderResult.OVERFLOW;
            for (int i = 0; i < units; i++) put(out, in.get(at + i));
            in.position(at + units);
        }
        return CoderResult.UNDERFLOW;
    }

    private static void put(ByteBuffer out, char c) {
        if (c < 0x80) {
            out.put((byte) c);
        } else if (c < 0x800) {
            out.put((byte) (0xC0 | c >> 6)).put((byte) (0x80 | c & 0x3F));
        } else {
            out.put((byte) (0xE0 | c >> 12)).put((byte) (0x80 | c >> 6 & 0x3F)).put((byte) (0x80 | c & 0x3F));
        }
    }
}
