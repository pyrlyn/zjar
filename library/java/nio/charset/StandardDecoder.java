package java.nio.charset;

/** What src/streams.zig and src/library.zig need of decoders. */
final class StandardDecoder extends CharsetDecoder {
    private StandardDecoder(Charset charset) {
        super(charset);
    }

    static CharsetDecoder of(Charset charset) {
        return new StandardDecoder(charset);
    }

    static Charset charsetOf(CharsetDecoder decoder) {
        if (decoder == null) throw new NullPointerException("charset decoder");
        return decoder.charset();
    }

    /** What `zjar_decode_some` in src/runtime.c adds to the number of the charset. */
    static int action(CharsetDecoder decoder) {
        if (decoder == null || decoder.malformedInputAction() == CodingErrorAction.REPLACE) return 0;
        return decoder.malformedInputAction() == CodingErrorAction.REPORT ? 1 << 8 : 2 << 8;
    }

    /** Fails if the result of `zjar_decode_some` has a number of malformed bytes. */
    static void check(int result) throws MalformedInputException {
        if (result >> 8 != 0) throw new MalformedInputException(result >> 8);
    }
}
