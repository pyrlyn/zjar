package sun.security.util;

import java.security.SecureRandom;

/**
 * What macOS does with keys. The native methods are in src/tls.c. A key of RSA is in the form of PKCS #1, and one of a
 * curve is a point, which is followed by the number if it is a private one.
 */
public final class SystemKeys {
    private SystemKeys() {
    }

    /** Returns 1 if the signature is right, 0 if it is not, or -1 if the system cannot say it. */
    public static native int verify(boolean isRsa, byte[] key, String algorithm, byte[] signed, byte[] signature);

    /** The power of a block that is all of RSA. Returns the size of the result, or -1. */
    public static native int raw(boolean isPrivate, byte[] key, byte[] block, byte[] result);

    /** Signs a digest with a key of a curve. Returns the size of the signature, or -1. */
    public static native int sign(byte[] key, byte[] digest, byte[] signature);

    /** What a private and a public key of a curve have in common. Returns the size of it, or -1. */
    public static native int agree(byte[] key, byte[] other, byte[] secret);

    /** Makes a private key. Returns its size, or -1. */
    public static native int make(boolean isRsa, int bits, byte[] key);

    /** The system takes no random numbers from anybody. */
    public static void check(SecureRandom random) {
        if (random != null && random.getClass() != SecureRandom.class) throw Der.stop("random numbers of the program for keys and signatures");
    }
}
