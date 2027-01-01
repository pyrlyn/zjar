package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Decodes a charset with one byte or more for each character, which are always the same ones. */
final class MultiDecoder extends CharsetDecoder {
    /** What Java says to a pair without a character. */
    enum Style {
        /** One wrong byte if the pair cannot be one because of either byte. */
        USUAL,
        /** Always as many as there are. */
        PLAIN,
        /** One unknown byte if the second one is a character. */
        SHORT,
        /** As many wrong bytes as there are up to the first that no code has at its place. */
        STRICT,
        /** One wrong byte in a pair, all wrong in four. */
        TAIWAN
    }

    private final MultiBytes table;
    private final Style style;
    /** Whether Java looks for room before it looks at the bytes. */
    private final boolean isRoomFirst;
    /** The bytes that are wrong without a second one. */
    private final String bad;

    MultiDecoder(Charset charset, MultiBytes table, float average, float max, Style style, boolean isRoomFirst, String bad) {
        super(charset, average, max);
        this.table = table;
        this.style = style;
        this.isRoomFirst = isRoomFirst;
        this.bad = bad;
    }

    @Override
    protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) {
        while (in.hasRemaining()) {
            if (isRoomFirst && !out.hasRemaining()) return CoderResult.OVERFLOW;
            int at = in.position();
            int first = in.get(at) & 0xFF;
            int point = table.single == null ? '\uFFFD' : table.single[first];
            int size = 1;
            if (point == '\uFFFD') {
                if (bad.indexOf(first) >= 0) return CoderResult.malformedForLength(1);
                PairBytes pairs = table.pairs;
                size = 2;
                if (table.before.length > 0 && (table.before[0] & 0xFF) == first) {
                    size = table.before[0] > 0xFF ? 4 : 3;
                    pairs = null;
                }
                if (in.remaining() < size) return CoderResult.UNDERFLOW;
                int next = in.get(at + 1) & 0xFF;
                for (int i = 0; pairs == null && i < table.before.length; i++) if (size == 3 || table.before[i] >> 8 == next) pairs = table.more[i];
                point = pairs == null ? 0 : pairs.at(in.get(at + size - 2) & 0xFF, in.get(at + size - 1) & 0xFF);
                if (point == 0) return wrong(in, at, size, first, next, pairs != null);
            }
            char second = point > 0x2FFFF ? (char) (point >> 16) : point > 0xFFFF ? Character.lowSurrogate(point) : 0;
            if (out.remaining() < (second == 0 ? 1 : 2)) return CoderResult.OVERFLOW;
            out.put(point > 0x2FFFF || point < 0x10000 ? (char) point : Character.highSurrogate(point));
            if (second != 0) out.put(second);
            in.position(at + size);
        }
        return CoderResult.UNDERFLOW;
    }

    private static boolean isHigh(int b) {
        return b >= 0xA1 && b <= 0xFE;
    }

    private CoderResult wrong(ByteBuffer in, int at, int size, int first, int next, boolean isKnown) {
        switch (style) {
            case USUAL:
                boolean canBe = table.pairs.characters[first] != null && table.pairs.characters[next] == null && table.single[next] == '\uFFFD';
                return canBe ? CoderResult.unmappableForLength(2) : CoderResult.malformedForLength(1);
            case SHORT:
                return CoderResult.unmappableForLength(table.single[next] == '\uFFFD' ? 2 : 1);
            case STRICT:
                if (!isKnown) return CoderResult.malformedForLength(2);
                for (int i = 1; i < size; i++) if (!isHigh(in.get(at + i) & 0xFF)) return CoderResult.malformedForLength(i + 1);
                break;
            case TAIWAN:
                if (size == 2 && !(isHigh(first) && isHigh(next))) return CoderResult.malformedForLength(1);
                if (!isKnown) return CoderResult.malformedForLength(2);
                if (size == 4 && !(isHigh(in.get(at + 2) & 0xFF) && isHigh(in.get(at + 3) & 0xFF))) return CoderResult.malformedForLength(4);
                break;
            default:
        }
        return CoderResult.unmappableForLength(size);
    }
}
