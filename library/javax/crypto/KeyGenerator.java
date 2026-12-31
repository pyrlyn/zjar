package javax.crypto;

import com.sun.crypto.provider.Providers;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidParameterException;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.SecureRandom;
import java.security.spec.AlgorithmParameterSpec;
import java.util.Locale;
import javax.crypto.spec.SecretKeySpec;
import sun.security.util.Der;

/** Without providers: the keys are for AES and HMAC. */
public class KeyGenerator {
    private final String algorithm;
    /** That of the keys. */
    private final String name;
    private int size;
    private SecureRandom random;

    private KeyGenerator(String algorithm, String name) {
        this.algorithm = algorithm;
        this.name = name;
        size = usual();
    }

    private int usual() {
        return switch (name) {
            case "AES" -> 16;
            case "HmacMD5", "HmacSHA1" -> 64;
            default -> Integer.parseInt(name.substring(name.length() - 3)) / 8;
        };
    }

    /** Java's generators for the older names are other ones. */
    private boolean isNewer() {
        return !name.equals("AES") && !name.equals("HmacMD5") && !name.equals("HmacSHA1");
    }

    public final String getAlgorithm() {
        return algorithm;
    }

    public static final KeyGenerator getInstance(String algorithm) throws NoSuchAlgorithmException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        String name = find(algorithm);
        if (name == null) throw new NoSuchAlgorithmException(algorithm + " KeyGenerator not available");
        return new KeyGenerator(algorithm, name);
    }

    public static final KeyGenerator getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        String name = find(algorithm);
        Providers.check(algorithm, provider, name != null);
        return new KeyGenerator(algorithm, name);
    }

    private static String find(String algorithm) {
        String name = algorithm.toUpperCase(Locale.ENGLISH);
        switch (name) {
            case "AES", "2.16.840.1.101.3.4.1", "OID.2.16.840.1.101.3.4.1": return "AES";
            case "ARCFOUR", "RC4", "1.2.840.113549.3.4", "OID.1.2.840.113549.3.4", "BLOWFISH", "CHACHA20", "DES", "DESEDE", "TRIPLEDES", "RC2": throw Der.stop("the KeyGenerator " + algorithm);
            default:
        }
        if (name.startsWith("SUNTLS")) throw Der.stop("the KeyGenerator " + algorithm);
        String digest = Providers.digest(algorithm);
        if (digest == null) return null;
        return "Hmac" + (digest.startsWith("SHA-") ? "SHA" + digest.substring(4) : digest);
    }

    public final void init(SecureRandom random) {
        if (isNewer()) size = usual();
        this.random = random;
    }

    public final void init(AlgorithmParameterSpec params) throws InvalidAlgorithmParameterException {
        init(params, null);
    }

    public final void init(AlgorithmParameterSpec params, SecureRandom random) throws InvalidAlgorithmParameterException {
        throw new InvalidAlgorithmParameterException((name.equals("AES") || isNewer() ? name : "HMAC-" + name.substring(4)) + " key generation does not take any parameters");
    }

    public final void init(int keysize) {
        init(keysize, null);
    }

    public final void init(int keysize, SecureRandom random) {
        if (name.equals("AES")) {
            if (keysize != 128 && keysize != 192 && keysize != 256) throw new InvalidParameterException("Wrong keysize: must be equal to 128, 192 or 256");
        } else if (keysize < 40 && isNewer()) {
            throw new InvalidParameterException("Key length must be at least 40 bits");
        }
        size = (keysize + 7) / 8;
        this.random = random;
    }

    public final SecretKey generateKey() {
        if (random == null) random = new SecureRandom();
        byte[] key = new byte[size];
        random.nextBytes(key);
        return new SecretKeySpec(key, name);
    }
}
