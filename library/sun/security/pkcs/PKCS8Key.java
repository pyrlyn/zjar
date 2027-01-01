package sun.security.pkcs;

import java.io.IOException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.util.Arrays;
import sun.security.util.Der;
import sun.security.util.NamedCurve;
import sun.security.x509.Algorithm;

/** A private key and how files have it (RFC 5958). */
public abstract class PKCS8Key implements PrivateKey {
    private static final long serialVersionUID = -3836890099307167124L;

    /** What is in such a file. */
    public static final class Content {
        public final Algorithm algorithm;
        /** The key itself, in the form of its algorithm. */
        public final byte[] key;

        public Content(byte[] encoded) throws InvalidKeyException {
            try {
                Der.checkStart(encoded);
                Der in = new Der(encoded);
                if (in.tag != Der.SEQUENCE) throw new InvalidKeyException("invalid key format");
                int version = in.next().number();
                if (version != 0 && version != 1) throw new InvalidKeyException("unknown version: " + version);
                algorithm = Algorithm.of(in.next());
                if (algorithm.parameters != null) {
                    Der parameters = new Der(algorithm.parameters);
                    if (algorithm.id.equals(Algorithm.EC)) NamedCurve.ofKey(parameters);
                    else if (algorithm.id.equals("1.2.840.10046.2.1") && parameters.tag != Der.SEQUENCE) throw new IOException("DH params parsing error");
                }
                Der bytes = in.next();
                if (bytes.tag != Der.BYTES) throw new IOException("DER input not an octet string");
                key = bytes.content();
                // Attributes and the public key. As in Java, they get lost.
                Der more = in.hasMore() ? in.next() : null;
                if (more != null && more.tag == 0xA0) more = in.hasMore() ? in.next() : null;
                if (more != null) {
                    if (more.tag != 0x81) throw new InvalidKeyException("Extra bytes");
                    if (version == 0) throw new InvalidKeyException("publicKey seen in v1");
                    if (in.hasMore()) throw new InvalidKeyException("Extra bytes");
                }
            } catch (IOException e) {
                throw new InvalidKeyException("IOException : " + e.getMessage());
            }
        }
    }

    private final byte[] encoded;

    protected PKCS8Key(Algorithm algorithm, byte[] key) throws InvalidKeyException {
        try {
            encoded = Der.encode(Der.SEQUENCE, Der.encode(Der.INTEGER, new byte[1]), algorithm.encodedForKey(), Der.encode(Der.BYTES, key));
        } catch (IOException e) {
            throw new InvalidKeyException("IOException : " + e.getMessage());
        }
    }

    @Override
    public String getFormat() {
        return "PKCS#8";
    }

    @Override
    public byte[] getEncoded() {
        return encoded.clone();
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Key key && MessageDigest.isEqual(encoded, key.getEncoded());
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(encoded);
    }
}
