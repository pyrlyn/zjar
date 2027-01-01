package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Decodes GB18030. */
final class FourDecoder extends CharsetDecoder {
    private final FourBytes table;

    FourDecoder(Charset charset, FourBytes table) {
        super(charset, 1, 2);
        this.table = table;
    }

    @Override
    protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) {
        while (in.hasRemaining()) {
            int at = in.position();
            int first = in.get(at) & 0xFF;
            int point = first;
            int size = 1;
            if (first >= 0x80) {
                if (first == 0x80 || first == 0xFF) return CoderResult.malformedForLength(1);
                if (in.remaining() < 2) return CoderResult.UNDERFLOW;
                int second = in.get(at + 1) & 0xFF;
                if (second < 0x30) return CoderResult.malformedForLength(1);
                size = 2;
                if (second < 0x3A) {
                    if (in.remaining() < 4) return CoderResult.UNDERFLOW;
                    size = 4;
                    int third = in.get(at + 2) & 0xFF;
                    int fourth = in.get(at + 3) & 0xFF;
                    if (third < 0x81 || third > 0xFE || fourth < 0x30 || fourth > 0x39) return CoderResult.malformedForLength(third < 0x81 || third > 0xFE ? 3 : 4);
                    int place = ((first - 0x81) * 10 + second - 0x30) * 1260 + (third - 0x81) * 10 + fourth - 0x30;
                    if (place >= FourBytes.COUNT && (place < FourBytes.HIGH || place >= FourBytes.HIGH + 0x100000)) return CoderResult.malformedForLength(4);
                    point = place < FourBytes.COUNT ? table.characters[place] : place - FourBytes.HIGH + 0x10000;
                } else {
                    point = table.pairs.at(first, second);
                    if (point == 0) return CoderResult.malformedForLength(2);
                }
            }
            if (out.remaining() < (point > 0xFFFF ? 2 : 1)) return CoderResult.OVERFLOW;
            if (point > 0xFFFF) out.put(Character.highSurrogate(point)).put(Character.lowSurrogate(point));
            else out.put((char) point);
            in.position(at + size);
        }
        return CoderResult.UNDERFLOW;
    }
}
