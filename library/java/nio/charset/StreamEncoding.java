package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Encodes for an `OutputStreamWriter` with an encoder that src/runtime.c does not know. */
final class StreamEncoding {
    private final CharsetEncoder encoder;
    /** What is left of a write. */
    private CharBuffer text;
    /** The first half of a pair that waits for the other, or -1. */
    private int half = -1;
    /** How many first halves the text begins with, if there was one that waits. */
    private int halves;
    private boolean isEncoded;
    private CoderResult result;

    StreamEncoding(CharsetEncoder encoder) {
        this.encoder = encoder;
    }

    String encoding() {
        return CharsetNames.oldName(encoder.charset());
    }

    /** Begins a write of these characters, or the end if there are none. */
    void start(char[] characters, int from, int to) {
        int waits = half < 0 ? 0 : 1;
        isEncoded = false;
        halves = 0;
        if (waits == 0 && characters != null) {
            text = CharBuffer.wrap(characters, from, to - from);
            return;
        }
        char[] all = new char[waits + to - from];
        if (waits > 0) all[0] = (char) half;
        if (characters != null) System.arraycopy(characters, from, all, waits, to - from);
        text = CharBuffer.wrap(all);
        if (waits > 0) while (halves < all.length && Character.isHighSurrogate(all[halves])) halves++;
    }

    /** Encodes from this place up to the limit, and gives the place after it. With `last` for the end. */
    int code(byte[] bytes, int at, int limit, boolean last) {
        ByteBuffer out = ByteBuffer.wrap(bytes, at, limit - at);
        result = isEncoded ? CoderResult.UNDERFLOW : encoder.encode(text, out, last);
        if (result.isUnderflow()) {
            isEncoded = true;
            half = text.remaining() == 1 ? text.get() : -1;
            if (last) result = encoder.flush(out);
        } else {
            // If the write ends here, Java has the half again until what comes after it is encoded too.
            half = halves > 0 && text.position() <= halves ? text.get(Math.min(text.position(), halves - 1)) : -1;
        }
        return out.position();
    }

    void check() throws CharacterCodingException {
        if (result.isError()) result.throwException();
    }

    boolean isFull() {
        return result.isOverflow();
    }
}
