package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Decodes the charsets with four bytes for each character. */
final class Utf32Decoder extends CharsetDecoder {
    private static final int MARK = 0xFEFF;

    /** Which byte comes first, when it is known. */
    private boolean isKnown;
    private boolean isLittle;

    Utf32Decoder(Charset charset) {
        super(charset, 0.25f, 1);
        implReset();
    }

    @Override
    protected void implReset() {
        isKnown = false;
        isLittle = charset().name().contains("LE");
    }

    @Override
    protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) {
        while (in.remaining() >= 4) {
            int at = in.position();
            int point = 0;
            for (int i = 0; i < 4; i++) point = point << 8 | in.get(isLittle ? at + 3 - i : at + i) & 0xFF;
            if (!isKnown) {
                isKnown = true;
                if (charset().name().equals("UTF-32") && point == Integer.reverseBytes(MARK)) {
                    isLittle = true;
                    point = MARK;
                }
                if (point == MARK) {
                    in.position(at + 4);
                    continue;
                }
            }
            if (point < 0 || point > Character.MAX_CODE_POINT || point < 0x10000 && Character.isSurrogate((char) point)) return CoderResult.malformedForLength(4);
            if (out.remaining() < Character.charCount(point)) return CoderResult.OVERFLOW;
            out.put(Character.toChars(point));
            in.position(at + 4);
        }
        return CoderResult.UNDERFLOW;
    }
}
