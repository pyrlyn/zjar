package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Encodes GB18030, which has all characters. */
final class FourEncoder extends CharsetEncoder {
    private final FourBytes table;

    FourEncoder(Charset charset, FourBytes table) {
        super(charset, 4, 4);
        this.table = table;
    }

    @Override
    protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
        while (in.hasRemaining()) {
            int at = in.position();
            char c = in.get(at);
            int point = c;
            if (Character.isSurrogate(c)) {
                CoderResult wrong = SingleEncoder.wrong(c, in, at, in.limit());
                if (!wrong.isUnmappable()) return wrong;
                point = Character.toCodePoint(c, in.get(at + 1));
            }
            int code = table.pairs.code(point);
            if (out.remaining() < (c < 0x80 ? 1 : code != 0 ? 2 : 4)) return CoderResult.OVERFLOW;
            if (c < 0x80) {
                out.put((byte) c);
            } else if (code != 0) {
                out.put((byte) (code >> 8)).put((byte) code);
            } else {
                int place = table.placeOf(point);
                out.put((byte) (0x81 + place / 12600)).put((byte) (0x30 + place / 1260 % 10));
                out.put((byte) (0x81 + place / 10 % 126)).put((byte) (0x30 + place % 10));
            }
            in.position(at + (point > 0xFFFF ? 2 : 1));
        }
        return CoderResult.UNDERFLOW;
    }
}
