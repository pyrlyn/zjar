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
    /** That of the program, if it made the key of one. */
    private final ECParameterSpec params;

    private ECPrivateKeyImpl(Algorithm algorithm, byte[] key, BigInteger s, NamedCurve curve, ECParameterSpec params) throws InvalidKeyException {
        super(algorithm, key);
        this.s = s;
        this.curve = curve;
        this.params = params;
    }

    public static ECPrivateKeyImpl of(BigInteger s, ECParameterSpec params) throws InvalidKeyException {
        NamedCurve curve = EcKeys.curve(params);
        byte[] key = Der.encode(Der.SEQUENCE, Der.encode(Der.INTEGER, new byte[] {1}), Der.encode(Der.BYTES, bytes(s, curve)));
        return new ECPrivateKeyImpl(Algorithm.key(Algorithm.EC, curve.encodedId), key, s, curve, params);
    }

    /** The end of the number, which is all that Java writes and signs with. */
    private static byte[] bytes(BigInteger s, NamedCurve curve) {
        byte[] bytes = s.toByteArray();
        byte[] all = new byte[curve.size()];
        int count = Math.min(bytes.length, all.length);
        System.arraycopy(bytes, bytes.length - count, all, all.length - count, count);
        return all;
    }

    byte[] bytes() {
        return bytes(s, curve);
    }

    NamedCurve curve() {
        return curve;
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
            NamedCurve curve = NamedCurve.ofKey(new Der(content.algorithm.parameters));
            return new ECPrivateKeyImpl(content.algorithm, content.key, new BigInteger(1, number.content()), curve, curve);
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
        return params;
    }

    @Override
    public BigInteger getS() {
        return s;
    }
}
