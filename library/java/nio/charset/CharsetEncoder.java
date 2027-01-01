package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.util.Arrays;

public abstract class CharsetEncoder {
    private final Charset charset;
    private CodingErrorAction malformedInputAction = CodingErrorAction.REPORT;
    private CodingErrorAction unmappableCharacterAction = CodingErrorAction.REPORT;

    private final float averageBytesPerChar;
    private final float maxBytesPerChar;
    private byte[] replacement;
    private int state;

    protected CharsetEncoder(Charset cs, float averageBytesPerChar, float maxBytesPerChar, byte[] replacement) {
        if (!(averageBytesPerChar > 0)) throw new IllegalArgumentException("Non-positive averageBytesPerChar");
        if (!(maxBytesPerChar > 0)) throw new IllegalArgumentException("Non-positive maxBytesPerChar");
        if (averageBytesPerChar > maxBytesPerChar) throw new IllegalArgumentException("averageBytesPerChar exceeds maxBytesPerChar");
        charset = cs;
        this.averageBytesPerChar = averageBytesPerChar;
        this.maxBytesPerChar = maxBytesPerChar;
        replaceWith(replacement);
    }

    protected CharsetEncoder(Charset cs, float averageBytesPerChar, float maxBytesPerChar) {
        this(cs, averageBytesPerChar, maxBytesPerChar, new byte[] {'?'});
    }

    public final Charset charset() {
        return charset;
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
        implReplaceWith(replacement);
        return this;
    }

    protected void implReplaceWith(byte[] newReplacement) {}

    public boolean isLegalReplacement(byte[] repl) {
        CharsetDecoder decoder = charset().newDecoder();
        CharBuffer out = CharBuffer.allocate((int) (repl.length * decoder.maxCharsPerByte()));
        return !decoder.decode(ByteBuffer.wrap(repl), out, true).isError();
    }

    public CodingErrorAction malformedInputAction() {
        return malformedInputAction;
    }

    public final CharsetEncoder onMalformedInput(CodingErrorAction newAction) {
        if (newAction == null) throw new IllegalArgumentException("Null action");
        malformedInputAction = newAction;
        implOnMalformedInput(newAction);
        return this;
    }

    protected void implOnMalformedInput(CodingErrorAction newAction) {}

    public CodingErrorAction unmappableCharacterAction() {
        return unmappableCharacterAction;
    }

    public final CharsetEncoder onUnmappableCharacter(CodingErrorAction newAction) {
        if (newAction == null) throw new IllegalArgumentException("Null action");
        unmappableCharacterAction = newAction;
        implOnUnmappableCharacter(newAction);
        return this;
    }

    protected void implOnUnmappableCharacter(CodingErrorAction newAction) {}

    public final float averageBytesPerChar() {
        return averageBytesPerChar;
    }

    public final float maxBytesPerChar() {
        return maxBytesPerChar;
    }

    public final CoderResult encode(CharBuffer in, ByteBuffer out, boolean endOfInput) {
        state = CoderState.coding(state, endOfInput);
        for (;;) {
            CoderResult result;
            try {
                result = encodeLoop(in, out);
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
                if (out.remaining() < replacement.length) return CoderResult.OVERFLOW;
                out.put(replacement);
            }
            in.position(in.position() + result.length());
        }
    }

    protected abstract CoderResult encodeLoop(CharBuffer in, ByteBuffer out);

    public final CoderResult flush(ByteBuffer out) {
        if (state == CoderState.FLUSHED) return CoderResult.UNDERFLOW;
        if (state != CoderState.END) throw CoderState.wrong(state, CoderState.FLUSHED);
        CoderResult result = implFlush(out);
        if (result.isUnderflow()) state = CoderState.FLUSHED;
        return result;
    }

    protected CoderResult implFlush(ByteBuffer out) {
        return CoderResult.UNDERFLOW;
    }

    public final CharsetEncoder reset() {
        implReset();
        state = CoderState.RESET;
        return this;
    }

    protected void implReset() {}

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

    /** Fails if this is in the middle of a text, else begins a new one. */
    final void begin() {
        if (state == CoderState.FLUSHED) {
            reset();
        } else if (state != CoderState.RESET) {
            throw CoderState.wrong(state, CoderState.CODING);
        }
    }

    private boolean canEncode(CharBuffer text) {
        begin();
        CodingErrorAction malformed = malformedInputAction();
        CodingErrorAction unmappable = unmappableCharacterAction();
        try {
            onMalformedInput(CodingErrorAction.REPORT);
            onUnmappableCharacter(CodingErrorAction.REPORT);
            encode(text);
            return true;
        } catch (CharacterCodingException e) {
            return false;
        } finally {
            onMalformedInput(malformed);
            onUnmappableCharacter(unmappable);
            reset();
        }
    }

    public boolean canEncode(char c) {
        return canEncode(CharBuffer.wrap(new char[] {c}));
    }

    public boolean canEncode(CharSequence cs) {
        return canEncode(cs instanceof CharBuffer ? ((CharBuffer) cs).duplicate() : CharBuffer.wrap(cs.toString()));
    }
}
