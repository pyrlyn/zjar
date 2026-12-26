package java.nio.charset;

/** What src/writers.zig and src/library.zig need of encoders, and java.nio.file. */
final class StandardEncoder extends CharsetEncoder {
    private StandardEncoder(Charset charset) {
        super(charset);
    }

    static CharsetEncoder of(Charset charset) {
        return new StandardEncoder(charset);
    }

    static Charset charsetOf(CharsetEncoder encoder) {
        if (encoder == null) throw new NullPointerException("charset encoder");
        return encoder.charset();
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
