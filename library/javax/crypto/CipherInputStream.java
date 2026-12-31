package javax.crypto;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

public class CipherInputStream extends FilterInputStream {
    private final Cipher cipher;
    private final InputStream input;
    private final byte[] bytes = new byte[512];
    /** What the cipher made of them, without what is read already. */
    private byte[] ready = new byte[0];
    private int at;
    private boolean isDone;
    private boolean isClosed;

    public CipherInputStream(InputStream is, Cipher c) {
        super(is);
        input = is;
        cipher = c;
    }

    /** Whether there is something to read. */
    private boolean fill() throws IOException {
        while (at == ready.length) {
            if (isDone) return false;
            int count = input.read(bytes);
            at = 0;
            ready = new byte[0];
            if (count >= 0) {
                cipher.getOutputSize(count);
                byte[] made = cipher.update(bytes, 0, count);
                if (made != null) ready = made;
                continue;
            }
            isDone = true;
            try {
                ready = cipher.end(null, 0, 0, Integer.MAX_VALUE - 1);
            } catch (IllegalBlockSizeException | BadPaddingException | ShortBufferException e) {
                throw new IOException(e);
            }
        }
        return true;
    }

    @Override
    public int read() throws IOException {
        return fill() ? ready[at++] & 0xFF : -1;
    }

    @Override
    public int read(byte[] b) throws IOException {
        return read(b, 0, b.length);
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        if (!fill()) return -1;
        if (len <= 0) return 0;
        int count = Math.min(len, ready.length - at);
        if (b != null) System.arraycopy(ready, at, b, off, count);
        at += count;
        return count;
    }

    @Override
    public long skip(long n) throws IOException {
        long count = Math.max(0, Math.min(n, ready.length - at));
        at += (int) count;
        return count;
    }

    @Override
    public int available() throws IOException {
        return ready.length - at;
    }

    @Override
    public void close() throws IOException {
        if (isClosed) return;
        isClosed = true;
        input.close();
        if (!isDone) {
            try {
                cipher.end(null, 0, 0, Integer.MAX_VALUE - 1);
            } catch (IllegalBlockSizeException | BadPaddingException | ShortBufferException e) {
                // Nobody reads the end.
            }
        }
        at = 0;
        ready = new byte[0];
    }

    @Override
    public boolean markSupported() {
        return false;
    }
}
