package java.security;

import java.util.Random;
import sun.security.provider.SystemRandom;

/** The numbers of the system. A seed is not needed and changes nothing, as in Java with `NativePRNG`. */
public class SecureRandom extends Random {
    private static final long serialVersionUID = 4940670005562187L;

    private final String algorithm;

    public SecureRandom() {
        this("NativePRNG");
    }

    public SecureRandom(byte[] seed) {
        this();
        setSeed(seed);
    }

    private SecureRandom(String algorithm) {
        super(0);
        this.algorithm = algorithm;
    }

    public static SecureRandom getInstance(String algorithm) throws NoSuchAlgorithmException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        switch (algorithm.toUpperCase(java.util.Locale.ENGLISH)) {
            case "NATIVEPRNG", "NATIVEPRNGBLOCKING", "NATIVEPRNGNONBLOCKING", "DRBG", "SHA1PRNG": return new SecureRandom(algorithm);
            default: throw new NoSuchAlgorithmException(algorithm + " SecureRandom not available");
        }
    }

    public static SecureRandom getInstanceStrong() throws NoSuchAlgorithmException {
        return new SecureRandom("NativePRNGBlocking");
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public String toString() {
        return algorithm;
    }

    public void setSeed(byte[] seed) {
        if (seed == null) throw new NullPointerException();
    }

    public void setSeed(long seed) {
    }

    public void nextBytes(byte[] bytes) {
        if (bytes == null) throw new NullPointerException();
        SystemRandom.fill(bytes);
    }

    protected final int next(int numBits) {
        byte[] bytes = new byte[4];
        SystemRandom.fill(bytes);
        int number = bytes[0] << 24 | (bytes[1] & 255) << 16 | (bytes[2] & 255) << 8 | bytes[3] & 255;
        return numBits == 0 ? 0 : number >>> 32 - numBits;
    }

    public static byte[] getSeed(int numBytes) {
        return new SecureRandom().generateSeed(numBytes);
    }

    public byte[] generateSeed(int numBytes) {
        if (numBytes < 0) throw new IllegalArgumentException("numBytes cannot be negative");
        byte[] seed = new byte[numBytes];
        SystemRandom.fill(seed);
        return seed;
    }

    public void reseed() {
    }
}
