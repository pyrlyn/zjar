package javax.crypto;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;

public class CipherOutputStream extends FilterOutputStream {
    private final Cipher cipher;
    private final byte[] single = new byte[1];
    private boolean isClosed;

    public CipherOutputStream(OutputStream os, Cipher c) {
        super(os);
        cipher = c;
    }

    @Override
    public void write(int b) throws IOException {
        single[0] = (byte) b;
        write(single, 0, 1);
    }

    @Override
    public void write(byte[] b) throws IOException {
        write(b, 0, b.length);
    }

    @Override
    public void write(byte[] b, int off, int len) throws IOException {
        byte[] made = cipher.update(b, off, len);
        if (made != null && made.length > 0) out.write(made, 0, made.length);
    }

    @Override
    public void flush() throws IOException {
        out.flush();
    }

    @Override
    public void close() throws IOException {
        if (isClosed) return;
        isClosed = true;
        try {
            byte[] made = cipher.end(null, 0, 0, Integer.MAX_VALUE - 1);
            if (made.length > 0) out.write(made, 0, made.length);
        } catch (IllegalBlockSizeException | BadPaddingException | ShortBufferException e) {
            // Java does not tell anybody either.
        }
        flush();
        out.close();
    }
}
