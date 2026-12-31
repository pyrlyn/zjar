package sun.security.rsa;

import java.io.IOException;
import java.math.BigInteger;
import java.security.InvalidKeyException;
import java.security.PrivateKey;
import java.security.interfaces.RSAPrivateCrtKey;
import sun.security.pkcs.PKCS8Key;
import sun.security.util.Der;
import sun.security.x509.Algorithm;

/** A private key with the primes that make it faster (RFC 8017, A.1.2). */
public final class RSAPrivateCrtKeyImpl extends PKCS8Key implements RSAPrivateCrtKey {
    private static final long serialVersionUID = -1326088454257084918L;

    private static final int MODULUS = 0;
    private static final int PUBLIC = 1;
    private static final int PRIVATE = 2;

    /** The modulus, both exponents, both primes, their exponents, and the coefficient. */
    private final BigInteger[] numbers;

    private RSAPrivateCrtKeyImpl(Algorithm algorithm, byte[] key, BigInteger[] numbers) throws InvalidKeyException {
        super(algorithm, key);
        this.numbers = numbers;
    }

    public static PrivateKey of(byte[] encoded) throws InvalidKeyException {
        if (encoded.length == 0) throw new InvalidKeyException("Missing key encoding");
        Content content = new Content(encoded);
        BigInteger[] numbers = new BigInteger[8];
        boolean isFast = true;
        try {
            Der key = new Der(content.key);
            if (key.size() != content.key.length) throw new IOException("extra data at the end");
            if (key.tag != Der.SEQUENCE) throw new IOException("Not a SEQUENCE");
            if (key.next().number() != 0) throw new IOException("Version must be 0");
            for (int i = 0; i < numbers.length; i++) {
                numbers[i] = RSAPublicKeyImpl.positive(key.next());
                if (i != MODULUS && i != PRIVATE && numbers[i].signum() == 0) isFast = false;
            }
            if (key.hasMore()) throw new IOException("Extra data available");
        } catch (IOException e) {
            throw new InvalidKeyException("Invalid RSA private key", e);
        }
        RSAPublicKeyImpl.checkName(content.algorithm.name());
        RSAPublicKeyImpl.check(numbers[MODULUS], numbers[PUBLIC]);
        return isFast ? new RSAPrivateCrtKeyImpl(content.algorithm, content.key, numbers) : new RSAPrivateKeyImpl(content.algorithm, numbers[MODULUS], numbers[PRIVATE]);
    }

    static RSAPrivateCrtKeyImpl of(BigInteger n, BigInteger e, BigInteger d, BigInteger p, BigInteger q, BigInteger pe, BigInteger qe, BigInteger coeff) throws InvalidKeyException {
        RSAPublicKeyImpl.check(n, e);
        return new RSAPrivateCrtKeyImpl(Algorithm.key(Algorithm.RSA, null), form(n, e, d, p, q, pe, qe, coeff), new BigInteger[] {n, e, d, p, q, pe, qe, coeff});
    }

    /** The key in the form of PKCS #1. */
    static byte[] form(BigInteger n, BigInteger e, BigInteger d, BigInteger p, BigInteger q, BigInteger pe, BigInteger qe, BigInteger coeff) {
        return Der.encode(Der.SEQUENCE, Der.encode(Der.INTEGER, new byte[1]), Der.encode(Der.INTEGER, n.toByteArray()), Der.encode(Der.INTEGER, e.toByteArray()), Der.encode(Der.INTEGER, d.toByteArray()),
            Der.encode(Der.INTEGER, p.toByteArray()), Der.encode(Der.INTEGER, q.toByteArray()), Der.encode(Der.INTEGER, pe.toByteArray()), Der.encode(Der.INTEGER, qe.toByteArray()), Der.encode(Der.INTEGER, coeff.toByteArray()));
    }

    @Override
    public String getAlgorithm() {
        return "RSA";
    }

    @Override
    public BigInteger getModulus() {
        return numbers[MODULUS];
    }

    @Override
    public BigInteger getPublicExponent() {
        return numbers[PUBLIC];
    }

    @Override
    public BigInteger getPrivateExponent() {
        return numbers[PRIVATE];
    }

    @Override
    public BigInteger getPrimeP() {
        return numbers[3];
    }

    @Override
    public BigInteger getPrimeQ() {
        return numbers[4];
    }

    @Override
    public BigInteger getPrimeExponentP() {
        return numbers[5];
    }

    @Override
    public BigInteger getPrimeExponentQ() {
        return numbers[6];
    }

    @Override
    public BigInteger getCrtCoefficient() {
        return numbers[7];
    }
}
