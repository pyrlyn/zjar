package sun.security.rsa;

import java.math.BigInteger;
import java.security.InvalidKeyException;
import java.security.interfaces.RSAPrivateKey;
import sun.security.pkcs.PKCS8Key;
import sun.security.util.Der;
import sun.security.x509.Algorithm;

/** A private key whose primes are not known. */
public final class RSAPrivateKeyImpl extends PKCS8Key implements RSAPrivateKey {
    private static final long serialVersionUID = -33106691987952810L;

    private final BigInteger modulus;
    private final BigInteger exponent;

    RSAPrivateKeyImpl(Algorithm algorithm, BigInteger modulus, BigInteger exponent) throws InvalidKeyException {
        super(algorithm, encode(modulus, exponent));
        this.modulus = modulus;
        this.exponent = exponent;
    }

    static RSAPrivateKeyImpl of(BigInteger modulus, BigInteger exponent) throws InvalidKeyException {
        RSAPublicKeyImpl.check(modulus, null);
        return new RSAPrivateKeyImpl(Algorithm.key(Algorithm.RSA, null), modulus, exponent);
    }

    /** With 0 for what is not known. */
    private static byte[] encode(BigInteger modulus, BigInteger exponent) {
        byte[] none = Der.encode(Der.INTEGER, new byte[1]);
        return Der.encode(Der.SEQUENCE, none, Der.encode(Der.INTEGER, modulus.toByteArray()), none, Der.encode(Der.INTEGER, exponent.toByteArray()), none, none, none, none, none);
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
    public BigInteger getPrivateExponent() {
        return exponent;
    }
}
