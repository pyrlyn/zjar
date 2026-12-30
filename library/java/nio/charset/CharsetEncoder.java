package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.util.Arrays;

public abstract class CharsetEncoder {
    private final Charset charset;
    private CodingErrorAction malformedInputAction = CodingErrorAction.REPORT;
    private CodingErrorAction unmappableCharacterAction = CodingErrorAction.REPORT;

    private byte[] replacement;
    private int state;

    CharsetEncoder(Charset charset) {
        this.charset = charset;
        replacement = usual();
    }

    public final Charset charset() {
        return charset;
    }

    private boolean isUtf16() {
        return charset.name().startsWith("UTF-16");
    }

    private byte[] usual() {
        if (!isUtf16()) return new byte[] {'?'};
        boolean little = charset.name().endsWith("LE");
        return new byte[] {(byte) (little ? 0xFD : 0xFF), (byte) (little ? 0xFF : 0xFD)};
    }

    /** Whether the replacement is the one of the charset. */
    final boolean isUsual() {
        return Arrays.equals(replacement, usual());
    }

    public final byte[] replacement() {
        return Arrays.copyOf(replacement, replacement.length);
    }

    public final CharsetEncoder replaceWith(byte[] newReplacement) {
        if (newReplacement == null) throw new IllegalArgumentException("Null replacement");
        int length = newReplacement.length;
        if (length == 0) throw new IllegalArgumentException("Empty replacement");
        if (length > maxBytesPerChar()) throw new IllegalArgumentException("Replacement too long");
        if (!isLegalReplacement(newReplacement)) throw new IllegalArgumentException("Illegal replacement");
        replacement = Arrays.copyOf(newReplacement, length);
        return this;
    }

    public boolean isLegalReplacement(byte[] repl) {
        CharsetDecoder decoder = charset.newDecoder();
        CharBuffer out = CharBuffer.allocate((int) (repl.length * decoder.maxCharsPerByte()));
        return !decoder.decode(ByteBuffer.wrap(repl), out, true).isError();
    }

    public CodingErrorAction malformedInputAction() {
        return malformedInputAction;
    }

    public final CharsetEncoder onMalformedInput(CodingErrorAction newAction) {
        if (newAction == null) throw new IllegalArgumentException("Null action");
        malformedInputAction = newAction;
        return this;
    }

    public CodingErrorAction unmappableCharacterAction() {
        return unmappableCharacterAction;
    }

    public final CharsetEncoder onUnmappableCharacter(CodingErrorAction newAction) {
        if (newAction == null) throw new IllegalArgumentException("Null action");
        unmappableCharacterAction = newAction;
        return this;
    }

    public final float averageBytesPerChar() {
        return isUtf16() ? 2 : charset.name().equals("UTF-8") ? 1.1f : 1;
    }

    public final float maxBytesPerChar() {
        if (charset.name().equals("UTF-16")) return 4;
        return isUtf16() ? 2 : charset.name().equals("UTF-8") ? 3 : 1;
    }

    public final CoderResult encode(CharBuffer in, ByteBuffer out, boolean endOfInput) {
        state = CoderState.coding(state, endOfInput);
        for (;;) {
            CoderResult result = encodeLoop(in, out);
            if (result.isOverflow()) return result;
            if (result.isUnderflow()) {
                if (!endOfInput || !in.hasRemaining()) return result;
                result = CoderResult.malformedForLength(in.remaining());
            }
            CodingErrorAction action = result.isMalformed() ? malformedInputAction : unmappableCharacterAction;
            if (action == CodingErrorAction.REPORT) return result;
            if (action == CodingErrorAction.REPLACE) {
                if (out.remaining() < replacement.length) return CoderResult.OVERFLOW;
                out.put(replacement);
            }
            in.position(in.position() + result.length());
        }
    }

    abstract CoderResult encodeLoop(CharBuffer in, ByteBuffer out);

    void implReset() {}

    public final CoderResult flush(ByteBuffer out) {
        if (state == CoderState.END) {
            state = CoderState.FLUSHED;
        } else if (state != CoderState.FLUSHED) {
            throw CoderState.wrong(state, CoderState.FLUSHED);
        }
        return CoderResult.UNDERFLOW;
    }

    public final CharsetEncoder reset() {
        implReset();
        state = CoderState.RESET;
        return this;
    }

    public final ByteBuffer encode(CharBuffer in) throws CharacterCodingException {
        int size = (int) (in.remaining() * averageBytesPerChar());
        ByteBuffer out = ByteBuffer.allocate(size);
        if (size == 0 && !in.hasRemaining()) return out;
        reset();
        for (;;) {
            CoderResult result = in.hasRemaining() ? encode(in, out, true) : CoderResult.UNDERFLOW;
            if (result.isUnderflow()) result = flush(out);
            if (result.isUnderflow()) break;
            if (result.isOverflow()) {
                size = 2 * size + 1;
                ByteBuffer larger = ByteBuffer.allocate(size);
                out.flip();
                larger.put(out);
                out = larger;
            } else {
                result.throwException();
            }
        }
        out.flip();
        return out;
    }

    public boolean canEncode(char c) {
        return !Character.isSurrogate(c) && c <= StandardEncoder.last(charset);
    }

    public boolean canEncode(CharSequence cs) {
        if (state != CoderState.RESET && state != CoderState.FLUSHED) throw CoderState.wrong(state, CoderState.CODING);
        reset();
        return StandardEncoder.problem(cs, charset) == null;
    }
}
