package sun.security.rsa;

import java.io.IOException;
import java.math.BigInteger;
import java.security.InvalidKeyException;
import java.security.interfaces.RSAPublicKey;
import sun.security.util.Der;
import sun.security.x509.Algorithm;
import sun.security.x509.X509Key;

public final class RSAPublicKeyImpl extends X509Key implements RSAPublicKey {
    private static final long serialVersionUID = 2644735423591199609L;

    private final BigInteger modulus;
    private final BigInteger exponent;

    private RSAPublicKeyImpl(BigInteger modulus, BigInteger exponent, byte[] encoded) {
        super(encoded);
        this.modulus = modulus;
        this.exponent = exponent;
    }

    public static X509Key of(Algorithm algorithm, byte[] value, byte[] encoded) throws InvalidKeyException {
        BigInteger modulus;
        BigInteger exponent;
        try {
            Der key = new Der(value);
            if (key.tag != Der.SEQUENCE) throw new IOException("Not a SEQUENCE");
            modulus = positive(key.next());
            exponent = positive(key.next());
            if (key.hasMore() || key.size() != value.length) throw new IOException("Extra data available");
        } catch (IOException e) {
            throw new InvalidKeyException("Invalid RSA public key", e);
        }
        check(modulus, exponent);
        return new RSAPublicKeyImpl(modulus, exponent, encoded);
    }

    /** What Java wants of the numbers of a key. */
    static void check(BigInteger modulus, BigInteger exponent) throws InvalidKeyException {
        int size = modulus.bitLength();
        if (size <= 512 - 8) throw new InvalidKeyException("RSA keys must be at least 512 bits long");
        if (size > 16384) throw new InvalidKeyException("RSA keys must be no longer than 16384 bits");
        if (size > 3072 && exponent.bitLength() > 64) throw new InvalidKeyException("RSA exponents can be no longer than 64 bits  if modulus is greater than 3072 bits");
    }

    static BigInteger positive(Der number) throws IOException {
        return new BigInteger(1, number.integer().toByteArray());
    }

    @Override
    public String getAlgorithm() {
        return "RSA";
    }

    @Override
    public BigInteger getModulus() {
        return modulus;
    }

    @Override
    public BigInteger getPublicExponent() {
        return exponent;
    }

    @Override
    public byte[] point() {
        return Der.encode(Der.SEQUENCE, Der.encode(Der.INTEGER, modulus.toByteArray()), Der.encode(Der.INTEGER, exponent.toByteArray()));
    }

    @Override
    public String toString() {
        return "Sun RSA public key, " + modulus.bitLength() + " bits\n  params: null\n  modulus: " + modulus + "\n  public exponent: " + exponent;
    }
}
