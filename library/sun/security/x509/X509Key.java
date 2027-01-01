package sun.security.x509;

import java.io.IOException;
import java.security.InvalidKeyException;
import java.security.PublicKey;
import java.util.Arrays;
import sun.security.ec.ECPublicKeyImpl;
import sun.security.rsa.RSAPublicKeyImpl;
import sun.security.util.Der;

/** A public key as a certificate has it. */
public abstract class X509Key implements PublicKey {
    private static final long serialVersionUID = -5359250853002055002L;

    private final byte[] encoded;

    protected X509Key(byte[] encoded) {
        this.encoded = encoded;
    }

    /** Null for an algorithm that zjar does not know. */
    static X509Key of(Der key) throws IOException {
        if (key.tag != Der.SEQUENCE) throw new IOException("corrupt subject key");
        Algorithm algorithm = Algorithm.of(key.next());
        Der bits = key.next();
        byte[] value = bits.bitBytes(Der.BITS);
        // Java gives a key of RSA the NULL that it should have.
        byte[] type = algorithm.id.equals("1.2.840.113549.1.1.1") && algorithm.parameters == null ? Der.encode(Der.SEQUENCE, Der.object(algorithm.id), Der.encode(Der.NULL)) : algorithm.encoded();
        byte[] encoded = Der.encode(Der.SEQUENCE, type, Der.encode(Der.BITS, new byte[] {bits.content()[0]}, value));
        X509Key made;
        try {
            made = switch (algorithm.id) {
                case "1.2.840.113549.1.1.1" -> RSAPublicKeyImpl.of(algorithm, value, encoded);
                case "1.2.840.10045.2.1" -> ECPublicKeyImpl.of(algorithm, value, encoded);
                default -> null;
            };
        } catch (InvalidKeyException e) {
            throw new IOException("subject key, " + e, e);
        }
        if (key.hasMore()) throw new IOException("excess subject key");
        return made;
    }

    @Override
    public String getFormat() {
        return "X.509";
    }

    @Override
    public byte[] getEncoded() {
        return encoded.clone();
    }

    /** What the system needs of it. */
    public abstract byte[] point();

    @Override
    public boolean equals(Object other) {
        return other instanceof X509Key that && Arrays.equals(encoded, that.encoded);
    }

    @Override
    public int hashCode() {
        int hash = encoded.length;
        for (byte part : encoded) hash += (part & 0xFF) * 37;
        return hash;
    }
}
