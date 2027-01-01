package java.security.cert;

import java.io.Serializable;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.PublicKey;
import java.security.SignatureException;
import java.util.Arrays;

public abstract class Certificate implements Serializable {
    private static final long serialVersionUID = -3585440601605666277L;

    private final String type;
    private int hash = -1;

    protected Certificate(String type) {
        this.type = type;
    }

    public final String getType() {
        return type;
    }

    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof Certificate that)) return false;
        try {
            return Arrays.equals(getEncoded(), that.getEncoded());
        } catch (CertificateException e) {
            return false;
        }
    }

    public int hashCode() {
        if (hash != -1) return hash;
        try {
            hash = Arrays.hashCode(getEncoded());
        } catch (CertificateException e) {
            hash = 0;
        }
        return hash;
    }

    public abstract byte[] getEncoded() throws CertificateEncodingException;

    public abstract void verify(PublicKey key) throws CertificateException, NoSuchAlgorithmException, InvalidKeyException, NoSuchProviderException, SignatureException;

    public abstract void verify(PublicKey key, String sigProvider) throws CertificateException, NoSuchAlgorithmException, InvalidKeyException, NoSuchProviderException, SignatureException;

    public abstract String toString();

    public abstract PublicKey getPublicKey();
}
