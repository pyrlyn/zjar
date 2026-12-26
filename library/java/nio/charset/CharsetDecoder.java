package java.nio.charset;

/** Tells an InputStreamReader what to do with bytes that are no text. There are no buffers to decode with it. */
public abstract class CharsetDecoder {
    private final Charset charset;
    private CodingErrorAction malformedInputAction = CodingErrorAction.REPORT;
    private CodingErrorAction unmappableCharacterAction = CodingErrorAction.REPORT;

    CharsetDecoder(Charset charset) {
        this.charset = charset;
    }

    public final Charset charset() {
        return charset;
    }

    public final String replacement() {
        return "\uFFFD";
    }

    public CodingErrorAction malformedInputAction() {
        return malformedInputAction;
    }

    public final CharsetDecoder onMalformedInput(CodingErrorAction newAction) {
        if (newAction == null) throw new IllegalArgumentException("Null action");
        malformedInputAction = newAction;
        return this;
    }

    public CodingErrorAction unmappableCharacterAction() {
        return unmappableCharacterAction;
    }

    public final CharsetDecoder onUnmappableCharacter(CodingErrorAction newAction) {
        if (newAction == null) throw new IllegalArgumentException("Null action");
        unmappableCharacterAction = newAction;
        return this;
    }

    public final float averageCharsPerByte() {
        return charset.name().startsWith("UTF-16") ? 0.5f : 1;
    }

    public final float maxCharsPerByte() {
        return 1;
    }

    public boolean isAutoDetecting() {
        return false;
    }
}
