package javax.crypto;

import com.sun.crypto.provider.Providers;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.ProviderException;
import java.security.SecureRandom;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.AlgorithmParameterSpec;
import java.util.Locale;
import javax.crypto.spec.SecretKeySpec;
import sun.security.ec.EcAgreement;
import sun.security.util.Der;

/** Without providers: the algorithm is ECDH. */
public class KeyAgreement {
    private final String algorithm;
    private final EcAgreement work = new EcAgreement();
    /** Java looks for a provider with the first key, and only once. */
    private boolean isChosen;
    private boolean hasFailed;

    private KeyAgreement(String algorithm, boolean isChosen) {
        this.algorithm = algorithm;
        this.isChosen = isChosen;
    }

    public final String getAlgorithm() {
        return algorithm;
    }

    public static final KeyAgreement getInstance(String algorithm) throws NoSuchAlgorithmException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        if (!isKnown(algorithm)) throw new NoSuchAlgorithmException("Algorithm " + algorithm + " not available");
        return new KeyAgreement(algorithm, false);
    }

    public static final KeyAgreement getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        Providers.check(algorithm, provider, isKnown(algorithm) ? "SunEC" : null);
        return new KeyAgreement(algorithm, true);
    }

    private static boolean isKnown(String algorithm) {
        String name = algorithm.toUpperCase(Locale.ENGLISH);
        if (name.equals("ECDH")) return true;
        switch (name.startsWith("OID.1.") ? name.substring(4) : name) {
            case "DH", "DIFFIEHELLMAN", "1.2.840.113549.1.3.1", "XDH", "X25519", "X448", "1.3.101.110", "1.3.101.111": throw Der.stop("the key agreement " + algorithm);
            default: return false;
        }
    }

    private void choose() {
        if (hasFailed && !isChosen) throw new ProviderException("Could not construct KeyAgreementSpi instance");
        isChosen = true;
    }

    public final void init(Key key) throws InvalidKeyException {
        init(key, (SecureRandom) null);
    }

    public final void init(Key key, SecureRandom random) throws InvalidKeyException {
        begin(key);
        work.init(key);
        isChosen = true;
    }

    public final void init(Key key, AlgorithmParameterSpec params) throws InvalidKeyException, InvalidAlgorithmParameterException {
        init(key, params, null);
    }

    public final void init(Key key, AlgorithmParameterSpec params, SecureRandom random) throws InvalidKeyException, InvalidAlgorithmParameterException {
        begin(key);
        if (params != null) throw new InvalidAlgorithmParameterException("Parameters not supported");
        work.init(key);
        isChosen = true;
    }

    private void begin(Key key) throws InvalidKeyException {
        if (isChosen) return;
        boolean isWrong = hasFailed || !(key instanceof ECPrivateKey || key instanceof ECPublicKey);
        hasFailed = true;
        if (isWrong) throw new InvalidKeyException("No installed provider supports this key: " + (key == null ? "(null)" : key.getClass().getName()));
    }

    /** There is never another phase, so it returns null. */
    public final Key doPhase(Key key, boolean lastPhase) throws InvalidKeyException, IllegalStateException {
        choose();
        work.phase(key, lastPhase);
        return null;
    }

    public final byte[] generateSecret() throws IllegalStateException {
        choose();
        return work.secret();
    }

    public final int generateSecret(byte[] sharedSecret, int offset) throws IllegalStateException, ShortBufferException {
        choose();
        if (sharedSecret == null) throw new NullPointerException("Cannot read the array length because \"sharedSecret\" is null");
        int size = work.size();
        if (offset + size > sharedSecret.length) throw new ShortBufferException("Need " + size + " bytes, only " + (sharedSecret.length - offset) + " available");
        byte[] secret = work.secret();
        System.arraycopy(secret, 0, sharedSecret, offset, secret.length);
        return secret.length;
    }

    public final SecretKey generateSecret(String algorithm) throws IllegalStateException, NoSuchAlgorithmException, InvalidKeyException {
        choose();
        if (algorithm == null) throw new NoSuchAlgorithmException("Algorithm must not be null");
        if (!algorithm.equalsIgnoreCase("TlsPremasterSecret") && !algorithm.equalsIgnoreCase("Generic")) throw new NoSuchAlgorithmException("Unsupported secret key algorithm: " + algorithm);
        return new SecretKeySpec(work.secret(), algorithm);
    }
}
