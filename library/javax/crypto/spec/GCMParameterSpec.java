package javax.crypto.spec;

import java.security.spec.AlgorithmParameterSpec;
import java.util.Arrays;

public class GCMParameterSpec implements AlgorithmParameterSpec {
    private byte[] iv;
    private int tLen;

    public GCMParameterSpec(int tLen, byte[] src) {
        if (src == null) throw new IllegalArgumentException("src array is null");
        set(tLen, src, 0, src.length);
    }

    public GCMParameterSpec(int tLen, byte[] src, int offset, int len) {
        set(tLen, src, offset, len);
    }

    private void set(int tLen, byte[] src, int offset, int len) {
        if (tLen < 0) throw new IllegalArgumentException("Length argument is negative");
        if (src == null || len < 0 || offset < 0 || len > src.length - offset) throw new IllegalArgumentException("Invalid buffer arguments");
        this.tLen = tLen;
        iv = Arrays.copyOfRange(src, offset, offset + len);
    }

    public int getTLen() {
        return tLen;
    }

    public byte[] getIV() {
        return iv.clone();
    }
}
