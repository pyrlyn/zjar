package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

public abstract class CharsetDecoder {
    private final Charset charset;
    private CodingErrorAction malformedInputAction = CodingErrorAction.REPORT;
    private CodingErrorAction unmappableCharacterAction = CodingErrorAction.REPORT;

    private final float averageCharsPerByte;
    private final float maxCharsPerByte;
    private String replacement = "\uFFFD";
    private int state;

    protected CharsetDecoder(Charset cs, float averageCharsPerByte, float maxCharsPerByte) {
        if (!(averageCharsPerByte > 0)) throw new IllegalArgumentException("Non-positive averageCharsPerByte");
        if (!(maxCharsPerByte > 0)) throw new IllegalArgumentException("Non-positive maxCharsPerByte");
        if (averageCharsPerByte > maxCharsPerByte) throw new IllegalArgumentException("averageCharsPerByte exceeds maxCharsPerByte");
        if (maxCharsPerByte < 1) throw new IllegalArgumentException("Replacement too long");
        charset = cs;
        this.averageCharsPerByte = averageCharsPerByte;
        this.maxCharsPerByte = maxCharsPerByte;
    }

    public final Charset charset() {
        return charset;
    }

    public final String replacement() {
        return replacement;
    }

    public final CharsetDecoder replaceWith(String newReplacement) {
        if (newReplacement == null) throw new IllegalArgumentException("Null replacement");
        if (newReplacement.length() == 0) throw new IllegalArgumentException("Empty replacement");
        if (newReplacement.length() > maxCharsPerByte()) throw new IllegalArgumentException("Replacement too long");
        replacement = newReplacement;
        implReplaceWith(newReplacement);
        return this;
    }

    protected void implReplaceWith(String newReplacement) {}

    public CodingErrorAction malformedInputAction() {
        return malformedInputAction;
    }

    public final CharsetDecoder onMalformedInput(CodingErrorAction newAction) {
        if (newAction == null) throw new IllegalArgumentException("Null action");
        malformedInputAction = newAction;
        implOnMalformedInput(newAction);
        return this;
    }

    protected void implOnMalformedInput(CodingErrorAction newAction) {}

    public CodingErrorAction unmappableCharacterAction() {
        return unmappableCharacterAction;
    }

    public final CharsetDecoder onUnmappableCharacter(CodingErrorAction newAction) {
        if (newAction == null) throw new IllegalArgumentException("Null action");
        unmappableCharacterAction = newAction;
        implOnUnmappableCharacter(newAction);
        return this;
    }

    protected void implOnUnmappableCharacter(CodingErrorAction newAction) {}

    public final float averageCharsPerByte() {
        return averageCharsPerByte;
    }

    public final float maxCharsPerByte() {
        return maxCharsPerByte;
    }

    public final CoderResult decode(ByteBuffer in, CharBuffer out, boolean endOfInput) {
        state = CoderState.coding(state, endOfInput);
        for (;;) {
            CoderResult result;
            try {
                result = decodeLoop(in, out);
            } catch (RuntimeException e) {
                throw new CoderMalfunctionError(e);
            }
            if (result.isOverflow()) return result;
            if (result.isUnderflow()) {
                if (!endOfInput || !in.hasRemaining()) return result;
                result = CoderResult.malformedForLength(in.remaining());
            }
            CodingErrorAction action = result.isMalformed() ? malformedInputAction : unmappableCharacterAction;
            if (action == CodingErrorAction.REPORT) return result;
            if (action == CodingErrorAction.REPLACE) {
                if (out.remaining() < replacement.length()) return CoderResult.OVERFLOW;
                out.put(replacement);
            }
            in.position(in.position() + result.length());
        }
    }

    protected abstract CoderResult decodeLoop(ByteBuffer in, CharBuffer out);

    public final CoderResult flush(CharBuffer out) {
        if (state == CoderState.FLUSHED) return CoderResult.UNDERFLOW;
        if (state != CoderState.END) throw CoderState.wrong(state, CoderState.FLUSHED);
        CoderResult result = implFlush(out);
        if (result.isUnderflow()) state = CoderState.FLUSHED;
        return result;
    }

    protected CoderResult implFlush(CharBuffer out) {
        return CoderResult.UNDERFLOW;
    }

    public final CharsetDecoder reset() {
        implReset();
        state = CoderState.RESET;
        return this;
    }

    protected void implReset() {}

    public final CharBuffer decode(ByteBuffer in) throws CharacterCodingException {
        int size = (int) (in.remaining() * averageCharsPerByte());
        CharBuffer out = CharBuffer.allocate(size);
        if (size == 0 && !in.hasRemaining()) return out;
        reset();
        for (;;) {
            CoderResult result = in.hasRemaining() ? decode(in, out, true) : CoderResult.UNDERFLOW;
            if (result.isUnderflow()) result = flush(out);
            if (result.isUnderflow()) break;
            if (result.isOverflow()) {
                size = 2 * size + 1;
                CharBuffer larger = CharBuffer.allocate(size);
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

    public boolean isAutoDetecting() {
        return false;
    }

    public boolean isCharsetDetected() {
        throw new UnsupportedOperationException();
    }

    public Charset detectedCharset() {
        throw new UnsupportedOperationException();
    }
}
