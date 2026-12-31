package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Encodes a charset with one byte or more for each character, which are always the same ones. */
final class MultiEncoder extends CharsetEncoder {
    private final MultiBytes table;
    /** The character that was read and can be one with the next, or 0. */
    private char left;

    MultiEncoder(Charset charset, MultiBytes table, float average, float max, byte[] replacement) {
        super(charset, average, max, replacement);
        this.table = table;
    }

    @Override
    public boolean isLegalReplacement(byte[] repl) {
        // What this charset has for an unknown character is none of its own.
        return repl.length == 2 && repl[0] == -2 && repl[1] == -2 && charset().name().equals("x-IBM834") || super.isLegalReplacement(repl);
    }

    @Override
    protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
        while (in.hasRemaining()) {
            int at = in.position();
            char c = in.get(at);
            if (left != 0) {
                int both = table.pairs.codeOfTwo(left, c);
                if (out.remaining() < 2) return CoderResult.OVERFLOW;
                put(out, both == 0 ? table.pairs.code(left) : both);
                left = 0;
                if (both != 0) in.position(at + 1);
                if (both != 0) continue;
            }
            if (table.pairs.isFirst(c)) {
                left = c;
                in.position(at + 1);
                continue;
            }
            int point = c;
            int units = 1;
            if (Character.isSurrogate(c)) {
                CoderResult wrong = SingleEncoder.wrong(c, in, at, in.limit());
                if (!wrong.isUnmappable()) return wrong;
                point = Character.toCodePoint(c, in.get(at + 1));
                units = 2;
            }
            int code = table.pairs.code(point);
            int before = 0;
            for (int i = 0; code == 0 && i < table.more.length; i++) {
                if (table.more[i] == null) break;
                code = table.more[i].code(point);
                before = table.before[i];
            }
            if (code == 0 && (point != 0 || table.single == null)) return CoderResult.unmappableForLength(units);
            int size = code < 0x100 && table.single != null ? 1 : code == 0 || before == 0 ? 2 : before < 0x100 ? 3 : 4;
            if (out.remaining() < size) return CoderResult.OVERFLOW;
            if (size > 2) out.put((byte) before);
            if (size > 3) out.put((byte) (before >> 8));
            if (size > 1) out.put((byte) (code >> 8));
            out.put((byte) code);
            in.position(at + units);
        }
        return CoderResult.UNDERFLOW;
    }

    private static void put(ByteBuffer out, int code) {
        out.put((byte) (code >> 8)).put((byte) code);
    }

    @Override
    protected CoderResult implFlush(ByteBuffer out) {
        if (left == 0) return CoderResult.UNDERFLOW;
        if (out.remaining() < 2) return CoderResult.OVERFLOW;
        put(out, table.pairs.code(left));
        left = 0;
        return CoderResult.UNDERFLOW;
    }

    @Override
    protected void implReset() {
        left = 0;
    }
}
