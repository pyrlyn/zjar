package java.nio.charset;

/** Tells an OutputStreamWriter what to do with text that the charset does not have. There are no buffers to encode with it. */
public abstract class CharsetEncoder {
    private final Charset charset;
    private CodingErrorAction malformedInputAction = CodingErrorAction.REPORT;
    private CodingErrorAction unmappableCharacterAction = CodingErrorAction.REPORT;

    CharsetEncoder(Charset charset) {
        this.charset = charset;
    }

    public final Charset charset() {
        return charset;
    }

    private boolean isUtf16() {
        return charset.name().startsWith("UTF-16");
    }

    public final byte[] replacement() {
        if (!isUtf16()) return new byte[] {'?'};
        boolean little = charset.name().endsWith("LE");
        return new byte[] {(byte) (little ? 0xFD : 0xFF), (byte) (little ? 0xFF : 0xFD)};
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

    public boolean canEncode(char c) {
        return !Character.isSurrogate(c) && c <= StandardEncoder.last(charset);
    }

    public boolean canEncode(CharSequence cs) {
        return StandardEncoder.problem(cs, charset) == null;
    }
}
