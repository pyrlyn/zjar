package java.nio.charset;

import java.io.InputStream;

/**
 * What a charset that src/runtime.c does not know does for `String`, readers and writers. The only class of it is
 * made by the constructor of such a charset, so a program without one has nothing of it.
 */
abstract class Coding {
    abstract String decode(Charset charset, byte[] bytes, int offset, int length);

    abstract byte[] encode(Charset charset, String text);

    abstract StreamDecoding reader(Charset charset, InputStream in);

    abstract StreamEncoding writer(Charset charset);
}
