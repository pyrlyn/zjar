package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Decodes a charset of the ISO-2022-JP family, where escape sequences choose what the bytes after them mean. */
final class EscapeDecoder extends CharsetDecoder {
    static final int ASCII = 0;
    static final int ROMAN = 1;
    static final int KATAKANA = 2;
    static final int KANJI = 3;
    static final int MORE_KANJI = 4;

    private final PairBytes kanji;
    /** The characters of the longest escape sequence, or null if the charset has none. */
    private final PairBytes more;
    private int mode;
    /** What was chosen before the control character that chooses katakana until another one. */
    private int before;

    EscapeDecoder(Charset charset, PairBytes kanji, PairBytes more) {
        super(charset, 0.5f, 1);
        this.kanji = kanji;
        this.more = more;
    }

    @Override
    protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) {
        while (in.hasRemaining()) {
            int at = in.position();
            int first = in.get(at) & 0xFF;
            if (first >= 0x80) return CoderResult.malformedForLength(1);
            if (first == 0x1B) {
                CoderResult wrong = escape(in, at);
                if (wrong != null) return wrong;
                continue;
            }
            if (first == 0x0E || first == 0x0F) {
                if (first == 0x0E) before = mode;
                mode = first == 0x0E ? KATAKANA : before;
                in.position(at + 1);
                continue;
            }
            if (!out.hasRemaining()) return CoderResult.OVERFLOW;
            int point = first;
            int size = 1;
            if (mode == KATAKANA) {
                if (first > 0x5F) return CoderResult.malformedForLength(1);
                point = first + 0xFF40;
            } else if (mode == ROMAN) {
                point = first == '\\' ? '\u00A5' : first == '~' ? '\u203E' : first;
            } else if (mode != ASCII) {
                if (in.remaining() < 2) return CoderResult.UNDERFLOW;
                size = 2;
                point = (mode == KANJI ? kanji : more).at(first, in.get(at + 1) & 0xFF);
                if (point == 0) return CoderResult.unmappableForLength(2);
            }
            out.put((char) point);
            in.position(at + size);
        }
        return CoderResult.UNDERFLOW;
    }

    /** Null if the sequence was read. */
    private CoderResult escape(ByteBuffer in, int at) {
        if (in.remaining() < 3) return CoderResult.UNDERFLOW;
        int second = in.get(at + 1);
        int third = in.get(at + 2);
        int size = 3;
        if (second == '(' && (third == 'B' || third == 'J' || third == 'I')) {
            mode = third == 'B' ? ASCII : third == 'J' ? ROMAN : KATAKANA;
        } else if (second == '$' && (third == '@' || third == 'B')) {
            mode = KANJI;
        } else if (second == '$' && third == '(' && more != null) {
            if (in.remaining() < 4) return CoderResult.UNDERFLOW;
            if (in.get(at + 3) != 'D') return CoderResult.malformedForLength(4);
            size = 4;
            mode = MORE_KANJI;
        } else {
            return CoderResult.malformedForLength(second == '(' || second == '$' ? 3 : 2);
        }
        in.position(at + size);
        return null;
    }

    @Override
    protected void implReset() {
        mode = ASCII;
        before = ASCII;
    }
}
