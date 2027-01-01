package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Encodes a charset of the ISO-2022-JP family, where escape sequences choose what the bytes after them mean. */
final class EscapeEncoder extends CharsetEncoder {
    private static final String[] ESCAPES = {"\033(B", "\033(J", "\033(I", "\033$B", "\033$(D"};

    private final PairBytes kanji;
    private final PairBytes more;
    private int mode;

    EscapeEncoder(Charset charset, PairBytes kanji, PairBytes more) {
        super(charset, 4, more == null ? 8 : 9, new byte[] {0x21, 0x29});
        this.kanji = kanji;
        this.more = more;
    }

    /** Whether the bytes for the sequence were written. */
    private boolean choose(int next, ByteBuffer out) {
        if (mode == next) return true;
        String escape = ESCAPES[next];
        if (out.remaining() < escape.length()) return false;
        for (int i = 0; i < escape.length(); i++) out.put((byte) escape.charAt(i));
        mode = next;
        return true;
    }

    @Override
    protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
        while (in.hasRemaining()) {
            int at = in.position();
            char c = in.get(at);
            int next = EscapeDecoder.KANJI;
            int code = kanji.code(c);
            if (c < 0x80) {
                next = EscapeDecoder.ASCII;
                code = c;
            } else if (c == '\u00A5' || c == '\u203E') {
                next = EscapeDecoder.ROMAN;
                code = c == '\u00A5' ? '\\' : '~';
            } else if (code == 0 && c >= '\uFF61' && c <= '\uFF9F') {
                next = EscapeDecoder.KATAKANA;
                code = c - 0xFF40;
            } else if (code == 0 && more != null) {
                next = EscapeDecoder.MORE_KANJI;
                code = more.code(c);
            }
            if (code == 0 && c != 0) {
                CoderResult wrong = SingleEncoder.wrong(c, in, at, in.limit());
                // The caller only writes the bytes that stand for an unknown character.
                boolean isReplaced = wrong.isUnmappable() && unmappableCharacterAction() == CodingErrorAction.REPLACE;
                int mode = replacement().length == 1 ? EscapeDecoder.ASCII : EscapeDecoder.KANJI;
                return isReplaced && !choose(mode, out) ? CoderResult.OVERFLOW : wrong;
            }
            if (!choose(next, out) || out.remaining() < (next < EscapeDecoder.KANJI ? 1 : 2)) return CoderResult.OVERFLOW;
            if (next >= EscapeDecoder.KANJI) out.put((byte) (code >> 8));
            out.put((byte) code);
            in.position(at + 1);
        }
        return CoderResult.UNDERFLOW;
    }

    @Override
    protected CoderResult implFlush(ByteBuffer out) {
        return choose(EscapeDecoder.ASCII, out) ? CoderResult.UNDERFLOW : CoderResult.OVERFLOW;
    }

    @Override
    protected void implReset() {
        mode = EscapeDecoder.ASCII;
    }
}
