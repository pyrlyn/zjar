package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Decodes a charset of IBM where one byte begins characters of two bytes and another one ends them. */
final class ShiftDecoder extends CharsetDecoder {
    private final MultiBytes table;
    private boolean isDouble;

    ShiftDecoder(Charset charset, MultiBytes table) {
        super(charset, 0.5f, 1);
        this.table = table;
    }

    @Override
    protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) {
        while (in.hasRemaining()) {
            int at = in.position();
            int first = in.get(at) & 0xFF;
            if (first == 0x0E || first == 0x0F) {
                if (isDouble == (first == 0x0E)) return CoderResult.malformedForLength(1);
                isDouble = !isDouble;
                in.position(at + 1);
                continue;
            }
            int point = table.single[first];
            if (isDouble) {
                if (in.remaining() < 2) return CoderResult.UNDERFLOW;
                int next = in.get(at + 1) & 0xFF;
                boolean canBe = first > 0x40 && first < 0xFF && next > 0x40 && next < 0xFF || first == 0x40 && next == 0x40;
                if (!canBe) return CoderResult.malformedForLength(2);
                point = table.pairs.at(first, next);
                if (point == 0) return CoderResult.unmappableForLength(2);
            } else if (point == '\uFFFD') {
                return CoderResult.unmappableForLength(1);
            }
            if (!out.hasRemaining()) return CoderResult.OVERFLOW;
            out.put((char) point);
            in.position(at + (isDouble ? 2 : 1));
        }
        return CoderResult.UNDERFLOW;
    }

    @Override
    protected void implReset() {
        isDouble = false;
    }
}
