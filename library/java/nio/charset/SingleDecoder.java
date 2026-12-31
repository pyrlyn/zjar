package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Decodes a charset with one byte for each character. */
final class SingleDecoder extends CharsetDecoder {
    private final SingleBytes table;

    SingleDecoder(Charset charset, SingleBytes table) {
        super(charset, 1, 1);
        this.table = table;
    }

    @Override
    protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) {
        char[] characters = table.characters;
        int end = in.limit();
        int room = out.limit();
        int at = in.position();
        int to = out.position();
        // Java looks for room first with arrays only.
        boolean first = in.hasArray() && out.hasArray();
        CoderResult result = CoderResult.UNDERFLOW;
        for (; at < end; at++) {
            char c = characters[in.get(at) & 0xFF];
            if (c == '\uFFFD' && !(first && to == room)) {
                result = CoderResult.unmappableForLength(1);
                break;
            }
            if (to == room) {
                result = CoderResult.OVERFLOW;
                break;
            }
            out.put(to++, c);
        }
        in.position(at);
        out.position(to);
        return result;
    }
}
