package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Decodes CESU-8, which is UTF-8 with each half of a surrogate pair for itself, also without the other one. */
final class Cesu8Decoder extends CharsetDecoder {
    Cesu8Decoder(Charset charset) {
        super(charset, 1, 1);
    }

    @Override
    protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) {
        while (in.hasRemaining()) {
            int at = in.position();
            int b = in.get(at) & 0xFF;
            int size = b < 0x80 ? 1 : b < 0xC2 || b >= 0xF0 ? 0 : b < 0xE0 ? 2 : 3;
            if (size == 0) return CoderResult.malformedForLength(1);
            if (in.remaining() < size) {
                return size == 3 && in.remaining() == 2 && !follows(b, in.get(at + 1)) ? CoderResult.malformedForLength(1) : CoderResult.UNDERFLOW;
            }
            // Java looks for room after it looked at the second of three bytes.
            if (size == 3 && !follows(b, in.get(at + 1))) return CoderResult.malformedForLength(1);
            if (!out.hasRemaining()) return CoderResult.OVERFLOW;
            int c = size == 1 ? b : b & 0xFF >> size + 1;
            for (int i = 1; i < size; i++) {
                byte next = in.get(at + i);
                if (next >> 6 != -2) return CoderResult.malformedForLength(i);
                c = c << 6 | next & 0x3F;
            }
            out.put((char) c);
            in.position(at + size);
        }
        return CoderResult.UNDERFLOW;
    }

    /** Whether this can be the second of three bytes. */
    private static boolean follows(int first, byte second) {
        return second >> 6 == -2 && (first != 0xE0 || (second & 0xFF) >= 0xA0);
    }
}
