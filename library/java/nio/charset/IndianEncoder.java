package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Encodes ISCII. */
final class IndianEncoder extends CharsetEncoder {
    /** Characters of two bytes, the first byte, and the second one. */
    private static final String TWO = "\u0950\u00A1\u00E9\u090C\u00A6\u00E9\u0961\u00A7\u00E9\u0960\u00AA\u00E9\u0962\u00DB\u00E9\u0963\u00DC\u00E9\u0944\u00DF\u00E9\u093D\u00EA\u00E9"
            + "\u0958\u00B3\u00E9\u0959\u00B4\u00E9\u095A\u00B5\u00E9\u095B\u00BA\u00E9\u095C\u00BF\u00E9\u095D\u00C0\u00E9\u095E\u00C9\u00E9"
            + "\u0951\u00F0\u00B5\u0952\u00F0\u00B8\u0970\u00F0\u00BF\u0965\u00EA\u00EA";

    // One for all questions as in Java, where a character that waits in it changes the next answer.
    private IndianDecoder decoder;

    IndianEncoder(Charset charset) {
        super(charset, 2, 2);
    }

    /** The one or two bytes of a character, or less than 0. */
    private static int code(char c) {
        if (c < 0x80) return c;
        if (c == '\u200C') return 0xE8;
        if (c == '\u200D') return 0xE9;
        if (c < '\u0901' || c > '\u0970') return -1;
        if (c == '\u0953' || c == '\u0954') return 0xFE;
        int one = IndianDecoder.CHARACTERS.indexOf(c);
        if (one >= 0) return one + 0xA1;
        int two = TWO.indexOf(c);
        return two < 0 ? -1 : TWO.charAt(two + 1) << 8 | TWO.charAt(two + 2);
    }

    @Override
    protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
        while (in.hasRemaining()) {
            int at = in.position();
            char c = in.get(at);
            int code = code(c);
            if (code < 0) return SingleEncoder.wrong(c, in, at, in.limit());
            if (out.remaining() < (code > 0xFF ? 2 : 1)) return CoderResult.OVERFLOW;
            if (code > 0xFF) out.put((byte) (code >> 8));
            out.put((byte) code);
            in.position(at + 1);
        }
        return CoderResult.UNDERFLOW;
    }

    @Override
    public boolean isLegalReplacement(byte[] repl) {
        if (decoder == null) decoder = new IndianDecoder(charset());
        return !decoder.reset().decode(ByteBuffer.wrap(repl), CharBuffer.allocate(repl.length), true).isError();
    }

    @Override
    public boolean canEncode(char c) {
        return code(c) >= 0;
    }
}
