package java.nio.charset;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.util.Arrays;

/** Decodes and encodes with the decoder and the encoder of the charset. */
final class CharsetCoding extends Coding {
    @Override
    String decode(Charset charset, byte[] bytes, int offset, int length) {
        if (length == 0) return "";
        CharsetDecoder cd = charset.newDecoder();
        char[] chars = new char[(int) (length * (double) cd.maxCharsPerByte())];
        CharBuffer out = CharBuffer.wrap(chars);
        // Not the bytes of the caller, which a decoder of the program could keep.
        ByteBuffer in = ByteBuffer.wrap(Arrays.copyOfRange(bytes, offset, offset + length));
        cd.onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE);
        finish(cd.decode(in, out, true));
        finish(cd.flush(out));
        return new String(chars, 0, out.position());
    }

    @Override
    byte[] encode(Charset charset, String text) {
        CharsetEncoder ce = charset.newEncoder();
        byte[] bytes = new byte[(int) (text.length() * (double) ce.maxBytesPerChar())];
        if (bytes.length == 0) return bytes;
        ByteBuffer out = ByteBuffer.wrap(bytes);
        ce.onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE);
        finish(ce.encode(CharBuffer.wrap(text.toCharArray()), out, true));
        finish(ce.flush(out));
        return Arrays.copyOf(bytes, out.position());
    }

    private static void finish(CoderResult result) {
        try {
            if (!result.isUnderflow()) result.throwException();
        } catch (CharacterCodingException e) {
            throw new Error(e);
        }
    }

    @Override
    StreamDecoding reader(Charset charset, InputStream in) {
        return new StreamDecoding(charset.newDecoder().onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE), in);
    }

    @Override
    StreamEncoding writer(Charset charset) {
        return new StreamEncoding(charset.newEncoder().onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE));
    }
}
