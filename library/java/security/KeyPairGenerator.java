package java.security;

import com.sun.crypto.provider.Providers;
import java.security.spec.AlgorithmParameterSpec;
import java.util.Locale;
import sun.security.ec.EcPairs;
import sun.security.rsa.RsaPairs;
import sun.security.util.Der;

public abstract class KeyPairGenerator extends KeyPairGeneratorSpi {
    private final String algorithm;

    protected KeyPairGenerator(String algorithm) {
        this.algorithm = algorithm;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public static KeyPairGenerator getInstance(String algorithm) throws NoSuchAlgorithmException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        String its = provider(algorithm);
        if (its == null) throw new NoSuchAlgorithmException(algorithm + " KeyPairGenerator not available");
        return new Delegate(algorithm, its.equals("SunEC"));
    }

    public static KeyPairGenerator getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        String its = provider(algorithm);
        Providers.check(algorithm, provider, its);
        return new Delegate(algorithm, its.equals("SunEC"));
    }

    /** The provider that Java has for it, or null. */
    private static String provider(String algorithm) {
        return switch (algorithm.toUpperCase(Locale.ENGLISH)) {
            case "RSA", "1.2.840.113549.1.1", "OID.1.2.840.113549.1.1", "1.2.840.113549.1.1.1" -> "SunRsaSign";
            case "EC", "ELLIPTICCURVE" -> "SunEC";
            default -> {
                if (Providers.isOtherKey(algorithm)) throw Der.stop("a KeyPairGenerator for " + algorithm);
                yield null;
            }
        };
    }

    public void initialize(int keysize) {
        initialize(keysize, new SecureRandom());
    }

    @Override
    public void initialize(int keysize, SecureRandom random) {}

    public void initialize(AlgorithmParameterSpec params) throws InvalidAlgorithmParameterException {
        initialize(params, new SecureRandom());
    }

    @Override
    public void initialize(AlgorithmParameterSpec params, SecureRandom random) throws InvalidAlgorithmParameterException {}

    public final KeyPair genKeyPair() {
        return generateKeyPair();
    }

    @Override
    public KeyPair generateKeyPair() {
        return null;
    }

    private static final class Delegate extends KeyPairGenerator {
        private final KeyPairGeneratorSpi its;

        Delegate(String algorithm, boolean isCurve) {
            super(algorithm);
            its = isCurve ? new EcPairs() : new RsaPairs();
        }

        @Override
        public void initialize(int keysize, SecureRandom random) {
            its.initialize(keysize, random);
        }

        @Override
        public void initialize(AlgorithmParameterSpec params, SecureRandom random) throws InvalidAlgorithmParameterException {
            its.initialize(params, random);
        }

        @Override
        public KeyPair generateKeyPair() {
            return its.generateKeyPair();
        }
    }
}
