package sun.security.ec;

import java.io.IOException;
import java.math.BigInteger;
import java.security.InvalidKeyException;
import java.security.PrivateKey;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.ECParameterSpec;
import sun.security.pkcs.PKCS8Key;
import sun.security.util.Der;
import sun.security.util.NamedCurve;
import sun.security.x509.Algorithm;

/** A number for one of the curves (RFC 5915). */
public final class ECPrivateKeyImpl extends PKCS8Key implements ECPrivateKey {
    private static final long serialVersionUID = 88695385615075129L;

    private final BigInteger s;
    private final NamedCurve curve;

    private ECPrivateKeyImpl(Content content, BigInteger s, NamedCurve curve) throws InvalidKeyException {
        super(content.algorithm, content.key);
        this.s = s;
        this.curve = curve;
    }

    public static PrivateKey of(byte[] encoded) throws InvalidKeyException {
        Content content = new Content(encoded);
        try {
            Der key = new Der(content.key);
            if (key.tag != Der.SEQUENCE) throw new IOException("Not a SEQUENCE");
            if (key.next().number() != 1) throw new IOException("Version must be 1");
            Der number = key.next();
            if (number.tag != Der.BYTES) throw new IOException("DER input not an octet string");
            // The curve again and the public key.
            if (key.peek() == 0xA0) key.next();
            if (key.peek() == 0xA1) key.next();
            if (key.hasMore()) throw new InvalidKeyException("Unexpected value: " + key.next());
            if (!content.algorithm.id.equals(Algorithm.EC) || content.algorithm.parameters == null) throw new InvalidKeyException("EC domain parameters must be encoded in the algorithm identifier");
            return new ECPrivateKeyImpl(content, new BigInteger(1, number.content()), NamedCurve.ofKey(new Der(content.algorithm.parameters)));
        } catch (IOException e) {
            throw new InvalidKeyException("Invalid EC private key", e);
        }
    }

    @Override
    public String getAlgorithm() {
        return "EC";
    }

    @Override
    public ECParameterSpec getParams() {
        return curve;
    }

    @Override
    public BigInteger getS() {
        return s;
    }
}
