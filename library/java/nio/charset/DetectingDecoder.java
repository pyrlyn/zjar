package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/**
 * Decodes Japanese text of an unknown charset. The first buffer with something other than ASCII in it decides: the
 * charset that can read all of it, and if both of the usual ones can, the one in which the text looks more like
 * Japanese.
 */
final class DetectingDecoder extends CharsetDecoder {
    // One of them once the charset is known. They have types of their own so that no decoder can hold itself.
    private EscapeDecoder escapes;
    private MultiDecoder pairs;

    DetectingDecoder(Charset charset) {
        super(charset, 0.5f, 1);
    }

    @Override
    protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) {
        while (!isCharsetDetected()) {
            if (!in.hasRemaining()) return CoderResult.UNDERFLOW;
            byte first = in.get(in.position());
            if (first < 0 || first == 0x1B) {
                detect(in, first);
                if (!isCharsetDetected()) return CoderResult.UNDERFLOW;
            } else {
                if (!out.hasRemaining()) return CoderResult.OVERFLOW;
                out.put((char) first);
                in.get();
            }
        }
        return escapes != null ? escapes.decodeLoop(in, out) : pairs.decodeLoop(in, out);
    }

    /** Finds nothing if there is not enough yet. */
    private void detect(ByteBuffer in, byte first) {
        CharBuffer text = CharBuffer.allocate(in.remaining());
        if (first == 0x1B) {
            Charset charset = Charset.forName("ISO-2022-JP");
            if (((EscapeDecoder) charset.newDecoder()).decodeLoop(in.duplicate(), text).isUnderflow()) {
                escapes = (EscapeDecoder) charset.newDecoder();
                return;
            }
        }
        MultiDecoder shift = (MultiDecoder) Charset.forName("Shift_JIS").newDecoder();
        MultiDecoder unix = (MultiDecoder) Charset.forName("EUC-JP").newDecoder();
        text.clear();
        ByteBuffer shiftRest = in.duplicate();
        boolean isShift = shift.decodeLoop(shiftRest, text).isUnderflow();
        text.clear();
        ByteBuffer unixRest = in.duplicate();
        boolean isUnix = unix.decodeLoop(unixRest, text).isUnderflow();
        if (isShift && isUnix) {
            if (shiftRest.position() == in.position() && unixRest.position() == in.position()) return;
            text.flip();
            isShift = shiftRest.hasRemaining() == unixRest.hasRemaining() ? !isJapanese(text) : unixRest.hasRemaining();
        }
        pairs = isShift || !isUnix ? shift : unix;
    }

    /** Whether there are two characters of hiragana or two narrow ones of katakana, without the punctuation. */
    private static boolean isJapanese(CharBuffer text) {
        int hiragana = 0;
        int narrow = 0;
        while (text.hasRemaining()) {
            char c = text.get();
            if (c >= '\u3041' && c <= '\u309F') hiragana++;
            if (c >= '\uFF65' && c <= '\uFF9F') narrow++;
        }
        return hiragana > 1 || narrow > 1;
    }

    @Override
    protected void implReset() {
        escapes = null;
        pairs = null;
    }

    @Override
    public boolean isAutoDetecting() {
        return true;
    }

    @Override
    public boolean isCharsetDetected() {
        return escapes != null || pairs != null;
    }

    @Override
    public Charset detectedCharset() {
        if (!isCharsetDetected()) throw new IllegalStateException("charset not yet detected");
        return escapes != null ? escapes.charset() : pairs.charset();
    }
}
