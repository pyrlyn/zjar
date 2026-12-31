package java.nio.charset;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** The decoder of each charset of `StandardCharsets` and x-UTF-16LE-BOM, and what src/streams.zig and src/library.zig need of it. */
final class StandardDecoder extends CharsetDecoder {
    private final String name;
    /** Of UTF-16, when it is known. */
    private boolean isKnown;
    private boolean isLittle;

    private StandardDecoder(Charset charset) {
        super(charset, charset.name().contains("UTF-16") ? 0.5f : 1, 1);
        name = charset.name();
        implReset();
    }

    static CharsetDecoder of(Charset charset) {
        return new StandardDecoder(charset);
    }

    static Charset charsetOf(CharsetDecoder decoder) {
        if (decoder == null) throw new NullPointerException("charset decoder");
        return decoder.charset();
    }

    /** For a reader with this decoder: null if `zjar_decode_some` does what it does. */
    static StreamDecoding streamOf(CharsetDecoder decoder, InputStream in) {
        return decoder instanceof StandardDecoder && !(decoder.charset() instanceof OtherCharset) ? null : new StreamDecoding(decoder, in);
    }

    /** For `Charset.decode`. */
    static CharBuffer decode(Charset charset, ByteBuffer bytes) {
        try {
            return charset.newDecoder().reset().onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE).decode(bytes);
        } catch (CharacterCodingException e) {
            throw new Error(e);
        }
    }

    @Override
    protected void implReset() {
        isLittle = name.contains("LE");
        isKnown = !name.equals("UTF-16") && !name.endsWith("BOM");
    }

    @Override
    protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) {
        return name.contains("UTF-16") ? decodeUtf16(in, out) : decodeBytes(in, out, name.equals("UTF-8"), name.equals("US-ASCII"));
    }

    private static CoderResult decodeBytes(ByteBuffer in, CharBuffer out, boolean utf8, boolean ascii) {
        int at = in.position();
        int end = in.limit();
        int to = out.position();
        int room = out.limit();
        // Java looks for room first with arrays and this charset only.
        boolean arrays = ascii && in.hasArray() && out.hasArray();
        CoderResult result = CoderResult.UNDERFLOW;
        while (at < end) {
            int b = in.get(at) & 0xFF;
            if (b < 0x80 || !utf8 && !ascii || arrays && to == room) {
                if (to == room) {
                    result = CoderResult.OVERFLOW;
                    break;
                }
                out.put(to++, (char) b);
                at++;
                continue;
            }
            int size = b < 0xC2 || ascii ? 0 : b < 0xE0 ? 2 : b < 0xF0 ? 3 : b < 0xF5 ? 4 : 0;
            int wrong = size == 0 ? 1 : wrong(in, b, at, Math.min(size, end - at));
            // Java looks at the last byte only if there is room.
            boolean fits = end - at >= size && room - to >= (size == 4 ? 2 : 1);
            if (wrong > 0 && (fits || size == 0 || wrong < size - 1)) {
                result = CoderResult.malformedForLength(wrong);
                break;
            }
            if (!fits) {
                if (end - at >= size) result = CoderResult.OVERFLOW;
                break;
            }
            int point = b & 0xFF >> size + 1;
            for (int i = 1; i < size; i++) point = point << 6 | in.get(at + i) & 0x3F;
            if (size < 4) {
                out.put(to++, (char) point);
            } else {
                out.put(to++, Character.highSurrogate(point));
                out.put(to++, Character.lowSurrogate(point));
            }
            at += size;
        }
        in.position(at);
        out.position(to);
        return result;
    }

    /** How many of the bytes of a character that are there are no text, or 0. */
    private static int wrong(ByteBuffer in, int first, int at, int size) {
        for (int i = 1; i < size; i++) {
            int b = in.get(at + i) & 0xFF;
            if (b >> 6 != 2) return i;
            if (i == 1 && (first == 0xE0 && b < 0xA0 || first == 0xF0 && b < 0x90 || first == 0xF4 && b > 0x8F)) return 1;
        }
        // Half of a surrogate pair.
        return size == 3 && first == 0xED && (in.get(at + 1) & 0xFF) >= 0xA0 ? 3 : 0;
    }

    private CoderResult decodeUtf16(ByteBuffer in, CharBuffer out) {
        while (in.remaining() > 1) {
            int at = in.position();
            char c = unit(in, at);
            if (!isKnown) {
                isKnown = true;
                if (c == 0xFEFF || c == 0xFFFE) {
                    if (c == 0xFFFE) isLittle = !isLittle;
                    in.position(at + 2);
                    continue;
                }
            }
            if (Character.isLowSurrogate(c)) return CoderResult.malformedForLength(2);
            if (Character.isHighSurrogate(c)) {
                if (in.remaining() < 4) return CoderResult.UNDERFLOW;
                char low = unit(in, at + 2);
                if (!Character.isLowSurrogate(low)) return CoderResult.malformedForLength(4);
                if (out.remaining() < 2) return CoderResult.OVERFLOW;
                out.put(c).put(low);
                in.position(at + 4);
            } else {
                if (!out.hasRemaining()) return CoderResult.OVERFLOW;
                out.put(c);
                in.position(at + 2);
            }
        }
        return CoderResult.UNDERFLOW;
    }

    private char unit(ByteBuffer in, int at) {
        int first = in.get(at) & 0xFF;
        int second = in.get(at + 1) & 0xFF;
        return (char) (isLittle ? second << 8 | first : first << 8 | second);
    }

    /** What `zjar_decode_some` in src/runtime.c adds to the number of the charset. */
    static int action(CharsetDecoder decoder) {
        if (decoder == null) return 0;
        if (decoder.malformedInputAction() == CodingErrorAction.REPLACE) return (decoder.replacement().charAt(0) ^ 0xFFFD) << 16;
        return decoder.malformedInputAction() == CodingErrorAction.REPORT ? 1 << 8 : 2 << 8;
    }

    /** Fails if the result of `zjar_decode_some` has a number of malformed bytes. */
    static void check(int result) throws MalformedInputException {
        if (result >> 8 != 0) throw new MalformedInputException(result >> 8);
    }
}
