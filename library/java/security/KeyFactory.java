package java.security;

import com.sun.crypto.provider.Providers;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.KeySpec;
import java.util.Locale;
import sun.security.ec.EcKeys;
import sun.security.rsa.RsaKeys;
import sun.security.util.Der;

/** Makes keys of numbers and of their encoding. */
public class KeyFactory {
    private final String algorithm;
    private final boolean isRsa;

    private KeyFactory(String algorithm, boolean isRsa) {
        this.algorithm = algorithm;
        this.isRsa = isRsa;
    }

    public static KeyFactory getInstance(String algorithm) throws NoSuchAlgorithmException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        String its = provider(algorithm);
        if (its == null) throw new NoSuchAlgorithmException(algorithm + " KeyFactory not available");
        return new KeyFactory(algorithm, its.equals("SunRsaSign"));
    }

    public static KeyFactory getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        String its = provider(algorithm);
        Providers.check(algorithm, provider, its);
        return new KeyFactory(algorithm, its.equals("SunRsaSign"));
    }

    /** The provider that Java has for it, or null. */
    private static String provider(String algorithm) {
        return switch (algorithm.toUpperCase(Locale.ENGLISH)) {
            case "RSA", "1.2.840.113549.1.1", "OID.1.2.840.113549.1.1", "1.2.840.113549.1.1.1" -> "SunRsaSign";
            case "EC", "ELLIPTICCURVE" -> "SunEC";
            default -> {
                if (Providers.isOtherKey(algorithm)) throw Der.stop("a KeyFactory for " + algorithm);
                yield null;
            }
        };
    }

    public final String getAlgorithm() {
        return algorithm;
    }

    public final PublicKey generatePublic(KeySpec keySpec) throws InvalidKeySpecException {
        return isRsa ? RsaKeys.generatePublic(keySpec) : EcKeys.generatePublic(keySpec);
    }

    public final PrivateKey generatePrivate(KeySpec keySpec) throws InvalidKeySpecException {
        return isRsa ? RsaKeys.generatePrivate(keySpec) : EcKeys.generatePrivate(keySpec);
    }

    public final <T extends KeySpec> T getKeySpec(Key key, Class<T> keySpec) throws InvalidKeySpecException {
        Key its;
        try {
            its = translateKey(key);
        } catch (InvalidKeyException e) {
            throw new InvalidKeySpecException(e);
        }
        return isRsa ? RsaKeys.spec(its, keySpec) : EcKeys.spec(its, keySpec);
    }

    public final Key translateKey(Key key) throws InvalidKeyException {
        return isRsa ? RsaKeys.translate(key) : EcKeys.of(key);
    }
}
