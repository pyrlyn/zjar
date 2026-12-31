package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Encodes the charsets with four bytes for each character. */
final class Utf32Encoder extends CharsetEncoder {
    private final boolean isLittle;
    private boolean needsMark;

    Utf32Encoder(Charset charset) {
        super(charset, 4, charset.name().endsWith("BOM") ? 8 : 4, charset.name().contains("LE") ? new byte[] {(byte) 0xFD, (byte) 0xFF, 0, 0} : new byte[] {0, 0, (byte) 0xFF, (byte) 0xFD});
        isLittle = charset.name().contains("LE");
        implReset();
    }

    @Override
    protected void implReset() {
        needsMark = charset().name().endsWith("BOM");
    }

    @Override
    protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
        if (needsMark && in.hasRemaining()) {
            if (out.remaining() < 4) return CoderResult.OVERFLOW;
            put(out, 0xFEFF);
            needsMark = false;
        }
        while (in.hasRemaining()) {
            int at = in.position();
            int point = in.get(at);
            if (Character.isSurrogate((char) point)) {
                CoderResult wrong = SingleEncoder.wrong((char) point, in, at, in.limit());
                if (!wrong.isUnmappable()) return wrong;
                point = Character.toCodePoint((char) point, in.get(at + 1));
            }
            if (out.remaining() < 4) return CoderResult.OVERFLOW;
            put(out, point);
            in.position(at + Character.charCount(point));
        }
        return CoderResult.UNDERFLOW;
    }

    private void put(ByteBuffer out, int point) {
        for (int i = 0; i < 4; i++) out.put((byte) (point >> (isLittle ? 8 * i : 24 - 8 * i)));
    }
}
