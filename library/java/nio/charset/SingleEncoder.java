package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Encodes a charset with one byte for each character. */
final class SingleEncoder extends CharsetEncoder {
    private final SingleBytes table;

    SingleEncoder(Charset charset, SingleBytes table) {
        super(charset, 1, 1);
        this.table = table;
    }

    @Override
    public boolean canEncode(char c) {
        return table.byteOf(c) >= 0;
    }

    @Override
    protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
        int end = in.limit();
        int room = out.limit();
        int at = in.position();
        int to = out.position();
        // Java looks for room first with arrays only.
        boolean first = in.hasArray() && out.hasArray();
        CoderResult result = CoderResult.UNDERFLOW;
        for (; at < end; at++) {
            if (first && to == room) {
                result = CoderResult.OVERFLOW;
                break;
            }
            char c = in.get(at);
            int code = table.byteOf(c);
            if (code < 0) {
                result = wrong(c, in, at, end);
                break;
            }
            if (to == room) {
                result = CoderResult.OVERFLOW;
                break;
            }
            out.put(to++, (byte) code);
        }
        in.position(at);
        out.position(to);
        return result;
    }

    /** The result for a character that the charset has not. */
    static CoderResult wrong(char c, CharBuffer in, int at, int end) {
        if (!Character.isSurrogate(c)) return CoderResult.unmappableForLength(1);
        if (Character.isLowSurrogate(c)) return CoderResult.malformedForLength(1);
        if (at + 1 == end) return CoderResult.UNDERFLOW;
        return Character.isLowSurrogate(in.get(at + 1)) ? CoderResult.unmappableForLength(2) : CoderResult.malformedForLength(1);
    }
}
