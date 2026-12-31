package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Decodes ISCII, in which a dot below makes another character of the one before it. */
final class IndianDecoder extends CharsetDecoder {
    /** The characters of the bytes from 0xA1 on. */
    static final String CHARACTERS = "\u0901\u0902\u0903\u0905\u0906\u0907\u0908\u0909\u090A\u090B\u090E\u090F\u0910\u090D\u0912\u0913"
            + "\u0914\u0911\u0915\u0916\u0917\u0918\u0919\u091A\u091B\u091C\u091D\u091E\u091F\u0920\u0921\u0922"
            + "\u0923\u0924\u0925\u0926\u0927\u0928\u0929\u092A\u092B\u092C\u092D\u092E\u092F\u095F\u0930\u0931"
            + "\u0932\u0933\u0934\u0935\u0936\u0937\u0938\u0939\u200D\u093E\u093F\u0940\u0941\u0942\u0943\u0946"
            + "\u0947\u0948\u0945\u094A\u094B\u094C\u0949\u094D\u093C\u0964\0\0\0\0\uFFFD\uFFFD"
            + "\u0966\u0967\u0968\u0969\u096A\u096B\u096C\u096D\u096E\u096F";
    /** The characters with a dot, and what they are together. */
    static final String DOTTED = "\u0901\u0950\u0907\u090C\u0908\u0961\u090B\u0960\u093F\u0962\u0940\u0963\u0943\u0944\u0964\u093D";
    private static final int HALANT = 0xE8;
    private static final int DOT = 0xE9;

    /** The character that is written when the next byte is known, or less than 0. */
    private int waiting = -1;
    /** The last byte if it changes the meaning of the next one, or 0. */
    private int before;

    IndianDecoder(Charset charset) {
        super(charset, 1, 1);
    }

    @Override
    protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) {
        while (in.hasRemaining()) {
            int code = in.get(in.position()) & 0xFF;
            char c = code < 0x80 ? (char) code : code == 0x80 ? '\u007F' : code > 0xA0 && code <= 0xFA ? CHARACTERS.charAt(code - 0xA1) : 0;
            boolean isWaiting = waiting >= 0;
            boolean isIgnored = before == 0xEF;
            if (c == 0 && code != 0 && !isWaiting && !isIgnored) return CoderResult.unmappableForLength(1);
            int next = -1;
            if (isIgnored) {
                c = '\uFFFD';
            } else if (isWaiting) {
                int with = code == DOT ? DOTTED.indexOf(waiting) : -1;
                if (with < 0) next = c == 0 && code != 0 ? '\uFFFF' : c;
                c = with < 0 ? (char) waiting : DOTTED.charAt(with + 1);
            } else if (DOTTED.indexOf(c) >= 0) {
                in.get();
                waiting = c;
                before = 0;
                continue;
            } else if (before == HALANT && (code == HALANT || code == DOT)) {
                c = code == HALANT ? '\u200C' : '\u200D';
            }
            if (!out.hasRemaining()) return CoderResult.OVERFLOW;
            out.put(c);
            in.get();
            waiting = next;
            boolean isIgnoring = (code == 0xEF || code == 0xF0) && !isIgnored;
            before = isIgnoring ? 0xEF : code == HALANT && !isWaiting && !isIgnored ? HALANT : 0;
        }
        return CoderResult.UNDERFLOW;
    }

    // As in Java nothing happens in reset: what waits is written by the next use if there was no flush.
    @Override
    protected CoderResult implFlush(CharBuffer out) {
        if (waiting >= 0) {
            if (!out.hasRemaining()) return CoderResult.OVERFLOW;
            out.put((char) waiting);
        }
        waiting = -1;
        before = 0;
        return CoderResult.UNDERFLOW;
    }
}
