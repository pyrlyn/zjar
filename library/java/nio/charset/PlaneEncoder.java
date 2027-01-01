package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Encodes the Korean and Chinese charsets of the ISO-2022 family. Each line says anew what the shift means. */
final class PlaneEncoder extends CharsetEncoder {
    /** By the plane, what says that the shift, or the sequence before each character of another plane, means it. */
    private final String[] escapes;
    private final PairBytes[] planes;
    private final boolean[] isKnown = new boolean[3];
    private boolean isShifted;

    PlaneEncoder(Charset charset, PairBytes[] planes, String escape) {
        super(charset, 4, 8);
        this.planes = planes;
        escapes = new String[] {escape, "\033$*H", "\033$+I"};
    }

    @Override
    public boolean isLegalReplacement(byte[] repl) {
        // Java takes no other one for the Chinese charsets.
        return charset().name().equals("ISO-2022-KR") ? super.isLegalReplacement(repl) : repl.length == 1 && repl[0] == '?';
    }

    @Override
    protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
        while (in.hasRemaining()) {
            int at = in.position();
            char c = in.get(at);
            if (c < 0x80) {
                if (out.remaining() < (isShifted ? 2 : 1)) return CoderResult.OVERFLOW;
                if (isShifted) out.put((byte) 0x0F);
                isShifted = false;
                if (c == '\n') forget();
                out.put((byte) c);
                in.position(at + 1);
                continue;
            }
            int code = 0;
            int plane = -1;
            while (code == 0 && ++plane < planes.length) code = planes[plane].code(c);
            if (code == 0) return SingleEncoder.wrong(c, in, at, in.limit());
            boolean isShift = plane == 0 && !isShifted;
            if (out.remaining() < (isKnown[plane] ? 0 : 4) + (plane > 0 ? 2 : isShift ? 1 : 0) + 2) return CoderResult.OVERFLOW;
            if (!isKnown[plane]) for (int i = 0; i < 4; i++) out.put((byte) escapes[plane].charAt(i));
            isKnown[plane] = true;
            if (isShift) {
                out.put((byte) 0x0E);
                isShifted = true;
            }
            if (plane > 0) out.put((byte) 0x1B).put((byte) ('N' + plane - 1));
            out.put((byte) (code >> 8 & 0x7F)).put((byte) (code & 0x7F));
            in.position(at + 1);
        }
        return CoderResult.UNDERFLOW;
    }

    private void forget() {
        for (int i = 0; i < 3; i++) isKnown[i] = false;
    }

    @Override
    protected void implReset() {
        forget();
        isShifted = false;
    }
}
