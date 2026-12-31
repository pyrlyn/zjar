package javax.crypto;

import com.sun.crypto.provider.PasswordWork;
import com.sun.crypto.provider.Providers;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.KeySpec;
import java.util.List;
import java.util.Locale;
import javax.crypto.interfaces.PBEKey;
import javax.crypto.spec.PBEKeySpec;
import sun.security.util.Der;

/** Without providers: the algorithms are PBKDF2 with HMAC. */
public class SecretKeyFactory {
    private static final List<String> NAMES = List.of("PBKDF2WithHmacSHA1", "PBKDF2WithHmacSHA224", "PBKDF2WithHmacSHA256", "PBKDF2WithHmacSHA384", "PBKDF2WithHmacSHA512");

    private final String algorithm;
    /** An index in the names, one below the number of the digest in CommonCrypto. */
    private final int kind;

    private SecretKeyFactory(String algorithm, int kind) {
        this.algorithm = algorithm;
        this.kind = kind;
    }

    public static final SecretKeyFactory getInstance(String algorithm) throws NoSuchAlgorithmException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        int kind = find(algorithm);
        if (kind < 0) throw new NoSuchAlgorithmException(algorithm + " SecretKeyFactory not available");
        return new SecretKeyFactory(algorithm, kind);
    }

    public static final SecretKeyFactory getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        int kind = find(algorithm);
        Providers.check(algorithm, provider, kind >= 0);
        return new SecretKeyFactory(algorithm, kind);
    }

    private static int find(String algorithm) {
        String name = algorithm.toUpperCase(Locale.ENGLISH);
        if (name.equals("1.2.840.113549.1.5.12") || name.equals("OID.1.2.840.113549.1.5.12")) return 0;
        for (int i = 0; i < NAMES.size(); i++) if (NAMES.get(i).equalsIgnoreCase(algorithm)) return i;
        if (Providers.isPassword(name) || name.equals("DES") || name.equals("DESEDE") || name.equals("TRIPLEDES")) throw Der.stop("the SecretKeyFactory " + algorithm);
        return -1;
    }

    public final String getAlgorithm() {
        return algorithm;
    }

    public final SecretKey generateSecret(KeySpec keySpec) throws InvalidKeySpecException {
        if (!(keySpec instanceof PBEKeySpec spec)) throw new InvalidKeySpecException("Invalid key spec");
        if (spec.getSalt() == null) throw new InvalidKeySpecException("Salt not found");
        if (spec.getKeyLength() == 0) throw new InvalidKeySpecException("Key length not found");
        return PasswordWork.key(spec, NAMES.get(kind), kind + 1);
    }

    public final KeySpec getKeySpec(SecretKey key, Class<?> keySpec) throws InvalidKeySpecException {
        PBEKey own = own(key);
        if (own == null) throw new InvalidKeySpecException("Invalid key format/algorithm");
        if (keySpec == null || !keySpec.isAssignableFrom(PBEKeySpec.class)) throw new InvalidKeySpecException("Invalid key spec");
        return new PBEKeySpec(own.getPassword(), own.getSalt(), own.getIterationCount(), 8 * own.getEncoded().length);
    }

    public final SecretKey translateKey(SecretKey key) throws InvalidKeyException {
        PBEKey own = own(key);
        if (own == null) throw new InvalidKeyException("Invalid key format/algorithm");
        return own;
    }

    private PBEKey own(SecretKey key) {
        if (key == null || !NAMES.get(kind).equalsIgnoreCase(key.getAlgorithm()) || !"RAW".equalsIgnoreCase(key.getFormat())) return null;
        if (!(key instanceof PBEKey own)) return null;
        if (!PasswordWork.isOwn(key)) throw Der.stop("a key from a password of the class " + key.getClass().getName());
        return own;
    }
}
