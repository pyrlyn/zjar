package sun.security.rsa;

import java.io.IOException;
import java.math.BigInteger;
import java.security.InvalidKeyException;
import java.security.ProviderException;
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
            if (key.size() != value.length) throw new IOException("extra data at the end");
            if (key.tag != Der.SEQUENCE) throw new IOException("Not a SEQUENCE");
            modulus = positive(key.next());
            exponent = positive(key.next());
            if (key.hasMore()) throw new IOException("Extra data available");
        } catch (IOException e) {
            throw new InvalidKeyException("Invalid RSA public key", e);
        }
        checkName(algorithm.name());
        check(modulus, exponent);
        checkExponent(modulus, exponent);
        return new RSAPublicKeyImpl(modulus, exponent, encoded);
    }

    static RSAPublicKeyImpl of(BigInteger modulus, BigInteger exponent) throws InvalidKeyException {
        check(modulus, exponent);
        checkExponent(modulus, exponent);
        try {
            byte[] value = Der.encode(Der.SEQUENCE, Der.encode(Der.INTEGER, modulus.toByteArray()), Der.encode(Der.INTEGER, exponent.toByteArray()));
            return new RSAPublicKeyImpl(modulus, exponent, Der.encode(Der.SEQUENCE, Algorithm.key(Algorithm.RSA, null).encoded(), Der.encode(Der.BITS, new byte[1], value)));
        } catch (IOException e) {
            throw new InvalidKeyException(e);
        }
    }

    /** As in Java, a signature with RSA is as good. */
    static void checkName(String name) throws InvalidKeyException {
        if (name.equals("RSASSA-PSS")) throw new InvalidKeyException("Expected a RSA key, but got " + name);
        if (!name.contains("RSA")) throw new InvalidKeyException(new ProviderException("Unsupported algorithm " + name));
    }

    private static void checkExponent(BigInteger modulus, BigInteger exponent) throws InvalidKeyException {
        if (exponent.compareTo(BigInteger.valueOf(3)) < 0) throw new InvalidKeyException("exponent is smaller than 3");
        if (exponent.compareTo(modulus) >= 0) throw new InvalidKeyException("exponent is larger than modulus");
    }

    /** What Java wants of the numbers of a key. The exponent is null if it is not known. */
    static void check(BigInteger n, BigInteger exponent) throws InvalidKeyException {
        // As in Java, a few bits less are enough.
        check(n.bitLength() + 7 & ~7, exponent, 512);
    }

    static void check(int size, BigInteger exponent, int least) throws InvalidKeyException {
        if (size < least) throw new InvalidKeyException("RSA keys must be at least " + least + " bits long");
        if (size > 16384) throw new InvalidKeyException("RSA keys must be no longer than 16384 bits");
        if (size > 3072 && exponent != null && exponent.bitLength() > 64) throw new InvalidKeyException("RSA exponents can be no longer than 64 bits  if modulus is greater than 3072 bits");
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
