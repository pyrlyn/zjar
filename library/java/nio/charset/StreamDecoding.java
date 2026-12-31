package java.nio.charset;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Reads for an `InputStreamReader` with a decoder that src/runtime.c does not know. */
final class StreamDecoding {
    private final CharsetDecoder decoder;
    private final InputStream in;
    private final ByteBuffer bytes = ByteBuffer.allocate(8192).flip();

    StreamDecoding(CharsetDecoder decoder, InputStream in) {
        this.decoder = decoder;
        this.in = in;
    }

    String encoding() {
        return CharsetNames.oldName(decoder.charset());
    }

    /** How many characters there are now from `from` up to `to`, which is more than `from`. Negative at the end. */
    int read(char[] characters, int from, int to) throws IOException {
        CharBuffer chars = CharBuffer.wrap(characters, from, to - from);
        if (from > 0) chars = chars.slice();
        boolean end = false;
        for (;;) {
            CoderResult result = decoder.decode(bytes, chars, end);
            if (result.isOverflow()) break;
            if (result.isError()) result.throwException();
            if (end || !chars.hasRemaining() || chars.position() > 0 && !isReady()) break;
            end = fill() < 0;
            if (end && chars.position() == 0 && !bytes.hasRemaining()) break;
        }
        if (end) decoder.reset();
        return end && chars.position() == 0 ? -1 : chars.position();
    }

    private int fill() throws IOException {
        bytes.compact();
        try {
            int count = in.read(bytes.array(), bytes.position(), bytes.remaining());
            if (count == 0) throw new IOException("Underlying input stream returned zero bytes");
            if (count > 0) bytes.position(bytes.position() + count);
            return count;
        } finally {
            bytes.flip();
        }
    }

    boolean hasBytes() {
        return bytes.hasRemaining();
    }

    private boolean isReady() {
        try {
            return in.available() > 0;
        } catch (IOException e) {
            return false;
        }
    }
}
