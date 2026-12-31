package sun.security.rsa;

import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import javax.crypto.BadPaddingException;
import sun.security.util.Der;
import sun.security.util.SystemKeys;

/** The powers that are all of RSA (RFC 8017, 5). A block has as many bytes as the modulus. */
public final class Powers {
    private Powers() {
    }

    /** How many bytes the modulus has. */
    public static int size(BigInteger modulus) {
        return (modulus.bitLength() + 7) / 8;
    }

    public static byte[] open(RSAPublicKey key, byte[] block) throws BadPaddingException {
        BigInteger modulus = key.getModulus();
        BigInteger number = new BigInteger(1, block);
        if (number.compareTo(modulus) >= 0) throw new BadPaddingException("Message is larger than modulus");
        byte[] form = Der.encode(Der.SEQUENCE, Der.encode(Der.INTEGER, modulus.toByteArray()), Der.encode(Der.INTEGER, key.getPublicExponent().toByteArray()));
        byte[] result = new byte[size(modulus)];
        return SystemKeys.raw(false, form, block, result) == result.length ? result : bytes(number.modPow(key.getPublicExponent(), modulus), result.length);
    }

    public static byte[] close(RSAPrivateKey key, byte[] block) throws BadPaddingException {
        BigInteger modulus = key.getModulus();
        BigInteger number = new BigInteger(1, block);
        if (number.compareTo(modulus) >= 0) throw new BadPaddingException("Message is larger than modulus");
        int size = size(modulus);
        if (!(key instanceof RSAPrivateCrtKey fast)) return bytes(number.modPow(key.getPrivateExponent(), modulus), size);
        BigInteger e = fast.getPublicExponent();
        byte[] result = new byte[size];
        // The system wants all the numbers to fit. Java uses only those of the primes.
        if (SystemKeys.raw(true, RSAPrivateCrtKeyImpl.form(modulus, e, fast.getPrivateExponent(), fast.getPrimeP(), fast.getPrimeQ(), fast.getPrimeExponentP(), fast.getPrimeExponentQ(), fast.getCrtCoefficient()), block, result) != size || !new BigInteger(1, result).modPow(e, modulus).equals(number)) {
            BigInteger p = fast.getPrimeP();
            BigInteger q = fast.getPrimeQ();
            BigInteger byP = number.modPow(fast.getPrimeExponentP(), p);
            BigInteger byQ = number.modPow(fast.getPrimeExponentQ(), q);
            BigInteger made = byP.subtract(byQ).multiply(fast.getCrtCoefficient()).mod(p).multiply(q).add(byQ);
            // A wrong one would give the key away.
            if (made.signum() < 0 || made.compareTo(modulus) >= 0 || !made.modPow(e, modulus).equals(number)) throw new BadPaddingException("RSA private key operation failed");
            result = bytes(made, size);
        }
        return result;
    }

    /** Puts the mask that a value gives (MGF1) over a part of a block. */
    public static void mask(byte[] block, int at, int size, MessageDigest digest, byte[] value) {
        int end = at + size;
        for (int i = 0; at < end; i++) {
            digest.update(value);
            for (byte part : digest.digest(new byte[] {(byte) (i >> 24), (byte) (i >> 16), (byte) (i >> 8), (byte) i})) if (at < end) block[at++] ^= part;
        }
    }

    /** A number that is not negative in this many bytes. */
    static byte[] bytes(BigInteger number, int size) {
        byte[] bytes = number.toByteArray();
        byte[] all = new byte[size];
        int count = Math.min(bytes.length, size);
        System.arraycopy(bytes, bytes.length - count, all, size - count, count);
        return all;
    }
}
