package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Encodes a charset of IBM where one byte begins characters of two bytes and another one ends them. */
final class ShiftEncoder extends CharsetEncoder {
    private final MultiBytes table;
    private boolean isDouble;

    ShiftEncoder(Charset charset, MultiBytes table) {
        super(charset, 4, 5, new byte[] {0x6F});
        this.table = table;
    }

    @Override
    protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
        while (in.hasRemaining()) {
            int at = in.position();
            char c = in.get(at);
            int code = table.pairs.code(c);
            if (code == 0 && c != 0) return SingleEncoder.wrong(c, in, at, in.limit());
            if (code > 0xFF != isDouble) {
                if (!out.hasRemaining()) return CoderResult.OVERFLOW;
                isDouble = !isDouble;
                out.put((byte) (isDouble ? 0x0E : 0x0F));
            }
            if (out.remaining() < (isDouble ? 2 : 1)) return CoderResult.OVERFLOW;
            if (isDouble) out.put((byte) (code >> 8));
            out.put((byte) code);
            in.position(at + 1);
        }
        return CoderResult.UNDERFLOW;
    }

    @Override
    protected CoderResult implFlush(ByteBuffer out) {
        if (!isDouble) return CoderResult.UNDERFLOW;
        if (!out.hasRemaining()) return CoderResult.OVERFLOW;
        out.put((byte) 0x0F);
        isDouble = false;
        return CoderResult.UNDERFLOW;
    }

    @Override
    protected void implReset() {
        isDouble = false;
    }
}
