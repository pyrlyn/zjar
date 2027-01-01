package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Decodes the Korean and Chinese charsets of the ISO-2022 family, whose escape sequences say what the shift means. */
final class PlaneDecoder extends CharsetDecoder {
    /** The Korean characters, or those of GB 2312 and of the first three planes of CNS 11643. The first ones follow the shift. */
    private final PairBytes[] planes;
    private final boolean isKorean;
    private PairBytes chosen;
    private boolean isShifted;

    PlaneDecoder(Charset charset, PairBytes[] planes) {
        super(charset, 1, 1);
        this.planes = planes;
        isKorean = planes.length == 1;
        chosen = planes[0];
    }

    @Override
    protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) {
        while (in.hasRemaining()) {
            int at = in.position();
            int first = in.get(at) & 0xFF;
            int size = 1;
            int point = first;
            PairBytes pairs = null;
            if (first == 0x0E || first == 0x0F) {
                isShifted = first == 0x0E;
                in.position(at + 1);
                continue;
            }
            if (first == 0x1B) {
                size = isKorean ? korean(in, at) : chinese(in, at);
                if (size == 0) return CoderResult.UNDERFLOW;
                if (size < 0) {
                    chosen = planes[0];
                    return CoderResult.malformedForLength(-size);
                }
                int second = in.get(at + 1);
                if (second == '$') {
                    in.position(at + size);
                    continue;
                }
                point = 0;
                if (!isKorean) {
                    pairs = planes[second - 'N' + 2];
                    chosen = planes[0];
                }
            } else if (isShifted) {
                size = 2;
                pairs = chosen;
            }
            if (!out.hasRemaining()) return CoderResult.OVERFLOW;
            if (in.remaining() < size) return CoderResult.UNDERFLOW;
            if (pairs != null) point = pairs.at(in.get(at + size - 2) & 0xFF | 0x80, in.get(at + size - 1) & 0xFF | 0x80);
            if (point > 0xFFFF) point = 0; // Java has none of them here, though it has them in the other charsets with these planes.
            if (point == 0 && size > 1) {
                if (!isKorean) return CoderResult.unmappableForLength(size);
                point = '\uFFFD';
            }
            out.put((char) point);
            in.position(at + size);
        }
        return CoderResult.UNDERFLOW;
    }

    /** How many bytes the sequence has, 0 if there are not enough yet, less than 0 for wrong ones. */
    private static int korean(ByteBuffer in, int at) {
        if (in.remaining() < 4) return 0;
        int second = in.get(at + 1);
        return second == 'N' || second == 'O' || second == '$' && in.get(at + 2) == ')' && in.get(at + 3) == 'C' ? 4 : -2;
    }

    private int chinese(ByteBuffer in, int at) {
        if (in.remaining() < 2) return 0;
        int second = in.get(at + 1);
        if (second == 'N' || second == 'O') return in.remaining() < 4 ? 0 : 4;
        if (second != '$') return -2;
        if (in.remaining() < 3) return 0;
        int third = in.get(at + 2);
        if (third == 'A') {
            chosen = planes[0];
            return 3;
        }
        if (third < ')' || third > '+') return -3;
        if (in.remaining() < 4) return 0;
        int fourth = in.get(at + 3);
        if (third == ')' && (fourth == 'A' || fourth == 'G')) {
            chosen = fourth == 'A' ? planes[0] : planes[1];
            return 4;
        }
        if (third == '*' && fourth == 'H' || third == '+' && fourth == 'I') {
            // In Java this also takes back what the shift to double bytes means.
            chosen = planes[0];
            return 4;
        }
        return -4;
    }

    @Override
    protected void implReset() {
        chosen = planes[0];
        isShifted = false;
    }
}
