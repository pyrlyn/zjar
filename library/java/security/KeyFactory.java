package java.security;

import java.security.spec.InvalidKeySpecException;
import java.security.spec.KeySpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Locale;
import sun.security.ec.ECPrivateKeyImpl;
import sun.security.rsa.RSAPrivateCrtKeyImpl;
import sun.security.util.Der;

/** Makes private keys of their encoding. */
public class KeyFactory {
    private final String algorithm;
    private final boolean isRsa;

    private KeyFactory(String algorithm, boolean isRsa) {
        this.algorithm = algorithm;
        this.isRsa = isRsa;
    }

    public static KeyFactory getInstance(String algorithm) throws NoSuchAlgorithmException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        return switch (algorithm.toUpperCase(Locale.ENGLISH)) {
            case "RSA", "1.2.840.113549.1.1", "OID.1.2.840.113549.1.1", "1.2.840.113549.1.1.1" -> new KeyFactory(algorithm, true);
            case "EC", "ELLIPTICCURVE" -> new KeyFactory(algorithm, false);
            case "DSA", "1.2.840.10040.4.1", "OID.1.2.840.10040.4.1", "1.3.14.3.2.12", "DH", "DIFFIEHELLMAN", "1.2.840.113549.1.3.1", "OID.1.2.840.113549.1.3.1",
                "EDDSA", "ED25519", "ED448", "1.3.101.112", "1.3.101.113", "OID.1.3.101.112", "OID.1.3.101.113", "XDH", "X25519", "X448", "1.3.101.110", "1.3.101.111", "OID.1.3.101.110", "OID.1.3.101.111",
                "RSASSA-PSS", "PSS", "1.2.840.113549.1.1.10", "OID.1.2.840.113549.1.1.10" -> throw Der.stop("a KeyFactory for " + algorithm);
            default -> throw new NoSuchAlgorithmException(algorithm + " KeyFactory not available");
        };
    }

    public final String getAlgorithm() {
        return algorithm;
    }

    public final PrivateKey generatePrivate(KeySpec keySpec) throws InvalidKeySpecException {
        if (!(keySpec instanceof PKCS8EncodedKeySpec spec)) throw new InvalidKeySpecException(isRsa ? "Only RSAPrivate(Crt)KeySpec and PKCS8EncodedKeySpec supported for RSA private keys" : "Only ECPrivateKeySpec and PKCS8EncodedKeySpec supported for EC private keys");
        try {
            return isRsa ? RSAPrivateCrtKeyImpl.of(spec.getEncoded()) : ECPrivateKeyImpl.of(spec.getEncoded());
        } catch (InvalidKeyException e) {
            throw new InvalidKeySpecException(e);
        }
    }
}
