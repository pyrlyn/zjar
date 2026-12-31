package sun.security.rsa;

import java.io.IOException;
import java.math.BigInteger;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.InvalidParameterException;
import java.security.KeyPair;
import java.security.KeyPairGeneratorSpi;
import java.security.ProviderException;
import java.security.SecureRandom;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.RSAKeyGenParameterSpec;
import sun.security.util.Der;
import sun.security.util.SystemKeys;

/** Makes keys of RSA (FIPS 186-4, B.3), with the system if it can. */
public final class RsaPairs extends KeyPairGeneratorSpi {
    private int size = 2048;
    private BigInteger exponent = RSAKeyGenParameterSpec.F4;
    private SecureRandom random;

    @Override
    public void initialize(int keysize, SecureRandom random) {
        try {
            initialize(new RSAKeyGenParameterSpec(keysize, RSAKeyGenParameterSpec.F4), random);
        } catch (InvalidAlgorithmParameterException e) {
            throw new InvalidParameterException(e.getMessage());
        }
    }

    @Override
    public void initialize(AlgorithmParameterSpec params, SecureRandom random) throws InvalidAlgorithmParameterException {
        if (!(params instanceof RSAKeyGenParameterSpec spec)) throw new InvalidAlgorithmParameterException("Params must be instance of RSAKeyGenParameterSpec");
        int size = spec.getKeysize();
        BigInteger exponent = spec.getPublicExponent();
        if (exponent == null) exponent = RSAKeyGenParameterSpec.F4;
        if (!exponent.testBit(0)) throw new InvalidAlgorithmParameterException("Public exponent must be an odd number");
        if (exponent.compareTo(RSAKeyGenParameterSpec.F0) < 0) throw new InvalidAlgorithmParameterException("Public exponent must be 3 or larger");
        if (exponent.bitLength() > size) throw new InvalidAlgorithmParameterException("Public exponent must be no longer than " + size + " bits");
        try {
            RSAPublicKeyImpl.check(size, exponent, 512);
        } catch (InvalidKeyException e) {
            throw new InvalidAlgorithmParameterException("Invalid key sizes", e);
        }
        this.size = size;
        this.exponent = exponent;
        this.random = random;
    }

    @Override
    public KeyPair generateKeyPair() {
        SystemKeys.check(random);
        BigInteger[] primes = size % 8 == 0 && size >= 1024 && size <= 4096 && exponent.equals(RSAKeyGenParameterSpec.F4) ? ofSystem() : own();
        BigInteger p = primes[0].max(primes[1]);
        BigInteger q = primes[0].min(primes[1]);
        BigInteger beforeP = p.subtract(BigInteger.ONE);
        BigInteger beforeQ = q.subtract(BigInteger.ONE);
        BigInteger d = exponent.modInverse(beforeP.multiply(beforeQ).divide(beforeP.gcd(beforeQ)));
        BigInteger modulus = p.multiply(q);
        try {
            return new KeyPair(RSAPublicKeyImpl.of(modulus, exponent), RSAPrivateCrtKeyImpl.of(modulus, exponent, d, p, q, d.mod(beforeP), d.mod(beforeQ), q.modInverse(p)));
        } catch (InvalidKeyException e) {
            throw new ProviderException(e);
        }
    }

    private BigInteger[] ofSystem() {
        byte[] key = new byte[3000];
        if (SystemKeys.make(true, size, key) < 0) throw new ProviderException("The system cannot make a key of RSA");
        try {
            Der in = new Der(key);
            // The version, the modulus and the exponents.
            for (int i = 0; i < 4; i++) in.next();
            return new BigInteger[] {in.next().integer(), in.next().integer()};
        } catch (IOException e) {
            throw new ProviderException(e);
        }
    }

    private BigInteger[] own() {
        SecureRandom random = new SecureRandom();
        // So far apart that nobody finds them from the root of the modulus.
        int apart = size / 2 - 100;
        while (true) {
            BigInteger p = prime((size + 1) / 2, random);
            BigInteger q = prime(size / 2, random);
            if (p.multiply(q).bitLength() == size && p.subtract(q).abs().bitLength() > apart) return new BigInteger[] {p, q};
        }
    }

    private BigInteger prime(int bits, SecureRandom random) {
        while (true) {
            BigInteger prime = BigInteger.probablePrime(bits, random);
            if (prime.subtract(BigInteger.ONE).gcd(exponent).equals(BigInteger.ONE)) return prime;
        }
    }
}
