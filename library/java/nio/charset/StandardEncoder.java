package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.util.Arrays;

/** The encoder of each charset of `StandardCharsets` and x-UTF-16LE-BOM, and what src/writers.zig, src/library.zig and java.nio.file need of it. */
final class StandardEncoder extends CharsetEncoder {
    private final String name;
    private boolean needsMark;

    private StandardEncoder(Charset charset) {
        super(charset, average(charset), most(charset), usual(charset));
        name = charset.name();
        implReset();
    }

    static CharsetEncoder of(Charset charset) {
        return new StandardEncoder(charset);
    }

    private static float average(Charset charset) {
        return charset.name().contains("UTF-16") ? 2 : charset.name().equals("UTF-8") ? 1.1f : 1;
    }

    private static float most(Charset charset) {
        String name = charset.name();
        return name.equals("UTF-16") || name.endsWith("BOM") ? 4 : name.contains("UTF-16") ? 2 : name.equals("UTF-8") ? 3 : 1;
    }

    private static byte[] usual(Charset charset) {
        String name = charset.name();
        if (!name.contains("UTF-16")) return new byte[] {'?'};
        boolean little = name.contains("LE");
        return new byte[] {(byte) (little ? 0xFD : 0xFF), (byte) (little ? 0xFF : 0xFD)};
    }

    static Charset charsetOf(CharsetEncoder encoder) {
        if (encoder == null) throw new NullPointerException("charset encoder");
        return encoder.charset();
    }

    /** For a writer with this encoder: null if `zjar_encode_some` does what it does, which has only the replacement of the charset. */
    static StreamEncoding streamOf(CharsetEncoder encoder) {
        Charset charset = encoder.charset();
        return encoder instanceof StandardEncoder && !(charset instanceof OtherCharset) && Arrays.equals(encoder.replacement(), usual(charset)) ? null : new StreamEncoding(encoder);
    }

    /** For `Charset.encode`. */
    static ByteBuffer encode(Charset charset, CharBuffer text) {
        try {
            return charset.newEncoder().reset().onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE).encode(text);
        } catch (CharacterCodingException e) {
            throw new Error(e);
        }
    }

    static ByteBuffer encode(Charset charset, String str) {
        return encode(charset, CharBuffer.wrap(str));
    }

    @Override
    protected void implReset() {
        needsMark = name.equals("UTF-16") || name.endsWith("BOM");
    }

    @Override
    public boolean canEncode(char c) {
        return !Character.isSurrogate(c) && c <= last(charset());
    }

    @Override
    public boolean canEncode(CharSequence cs) {
        begin();
        reset();
        return problem(cs, charset()) == null;
    }

    @Override
    protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
        boolean utf16 = name.contains("UTF-16");
        boolean little = name.contains("LE");
        int last = last(charset());
        int at = in.position();
        int end = in.limit();
        int to = out.position();
        int room = out.limit();
        // Java looks for room first with arrays and this charset only.
        boolean first = last == 0xFF && in.hasArray() && out.hasArray();
        CoderResult result = CoderResult.UNDERFLOW;
        if (needsMark && at < end) {
            if (room - to < 2) return CoderResult.OVERFLOW;
            to = unit(out, to, '\uFEFF', little);
            needsMark = false;
        }
        while (at < end) {
            if (first && to == room) {
                result = CoderResult.OVERFLOW;
                break;
            }
            char c = in.get(at);
            char low = 0;
            if (Character.isSurrogate(c)) {
                if (Character.isHighSurrogate(c)) {
                    if (at + 1 == end) break;
                    low = in.get(at + 1);
                }
                if (!Character.isLowSurrogate(low)) {
                    result = CoderResult.malformedForLength(1);
                    break;
                }
            }
            int units = low == 0 ? 1 : 2;
            int point = low == 0 ? c : Character.toCodePoint(c, low);
            if (point > last) {
                result = CoderResult.unmappableForLength(units);
                break;
            }
            int size = utf16 ? 2 * units : point < 0x80 || last == 0xFF ? 1 : point < 0x800 ? 2 : point < 0x10000 ? 3 : 4;
            if (room - to < size) {
                result = CoderResult.OVERFLOW;
                break;
            }
            if (utf16) {
                to = unit(out, to, c, little);
                if (units == 2) to = unit(out, to, low, little);
            } else if (size == 1) {
                out.put(to++, (byte) point);
            } else {
                out.put(to++, (byte) (0xF00 >> size | point >> 6 * (size - 1)));
                for (int i = size - 2; i >= 0; i--) out.put(to++, (byte) (0x80 | point >> 6 * i & 0x3F));
            }
            at += units;
        }
        in.position(at);
        out.position(to);
        return result;
    }

    private static int unit(ByteBuffer out, int at, char c, boolean little) {
        out.put(at, (byte) (little ? c : c >> 8));
        out.put(at + 1, (byte) (little ? c >> 8 : c));
        return at + 2;
    }

    /** The last character of a charset. */
    static int last(Charset charset) {
        String name = charset.name();
        return name.equals("US-ASCII") ? 0x7F : name.equals("ISO-8859-1") ? 0xFF : Character.MAX_CODE_POINT;
    }

    /** What `zjar_encode_some` in src/runtime.c adds to the number of the charset. */
    static int action(CharsetEncoder encoder) {
        return number(encoder.malformedInputAction()) << 8 | number(encoder.unmappableCharacterAction()) << 10;
    }

    private static int number(CodingErrorAction action) {
        return action == CodingErrorAction.REPLACE ? 0 : action == CodingErrorAction.REPORT ? 1 : 2;
    }

    /** Fails if `zjar_encode_some` says so in the bits above those of the action. */
    static void check(int result) throws CharacterCodingException {
        int problem = result >> 12 & 3;
        if (problem != 0) throw problem == 1 ? new MalformedInputException(1) : new UnmappableCharacterException(problem - 1);
    }

    /** The exception for the first part of a text that a charset does not have, or null. */
    static CharacterCodingException problem(CharSequence cs, Charset charset) {
        String text = cs.toString();
        int last = last(charset);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c <= last && !Character.isSurrogate(c)) continue;
            if (!Character.isSurrogate(c)) return new UnmappableCharacterException(1);
            if (Character.isLowSurrogate(c) || ++i == text.length() || !Character.isLowSurrogate(text.charAt(i))) return new MalformedInputException(1);
            if (last < Character.MAX_CODE_POINT) return new UnmappableCharacterException(2);
        }
        return null;
    }
}
