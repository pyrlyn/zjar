package javax.crypto.spec;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.security.MessageDigest;
import java.security.spec.KeySpec;
import java.util.Arrays;
import java.util.Locale;
import javax.crypto.SecretKey;

public class SecretKeySpec implements KeySpec, SecretKey {
    private static final long serialVersionUID = 6577238317307289933L;

    private byte[] key;
    private String algorithm;

    public SecretKeySpec(byte[] key, String algorithm) {
        if (key == null || algorithm == null) throw new IllegalArgumentException("Missing argument");
        if (key.length == 0) throw new IllegalArgumentException("Empty key");
        this.key = key.clone();
        this.algorithm = algorithm;
    }

    public SecretKeySpec(byte[] key, int offset, int len, String algorithm) {
        if (key == null || algorithm == null) throw new IllegalArgumentException("Missing argument");
        if (key.length == 0) throw new IllegalArgumentException("Empty key");
        if (key.length - offset < len) throw new IllegalArgumentException("Invalid offset/length combination");
        if (len < 0) throw new ArrayIndexOutOfBoundsException("len is negative");
        this.key = Arrays.copyOfRange(key, checked(offset), offset + len);
        this.algorithm = algorithm;
    }

    private static int checked(int offset) {
        if (offset < 0) throw new ArrayIndexOutOfBoundsException("offset is negative");
        return offset;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public String getFormat() {
        return "RAW";
    }

    public byte[] getEncoded() {
        return key.clone();
    }

    public int hashCode() {
        return hash(key, algorithm);
    }

    /** The one of all secret keys. */
    static int hash(byte[] key, String algorithm) {
        int hash = 0;
        for (int i = 1; i < key.length; i++) hash += key[i] * i;
        return hash ^ (algorithm.equalsIgnoreCase("TripleDES") ? "desede" : algorithm.toLowerCase(Locale.ENGLISH)).hashCode();
    }

    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof SecretKey other)) return false;
        String name = other.getAlgorithm();
        if (!name.equalsIgnoreCase(algorithm) && !(isTriple(name) && isTriple(algorithm))) return false;
        return MessageDigest.isEqual(key, other.getEncoded());
    }

    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (key == null || algorithm == null) throw new InvalidObjectException("Missing argument");
        // Nobody else has the array that is in this object now.
        key = key.clone();
        if (key.length == 0) throw new InvalidObjectException("Empty key");
    }

    private static boolean isTriple(String name) {
        return name.equalsIgnoreCase("DESede") || name.equalsIgnoreCase("TripleDES");
    }
}
