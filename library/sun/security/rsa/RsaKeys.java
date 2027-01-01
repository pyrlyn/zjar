package sun.security.rsa;

import java.security.InvalidKeyException;
import java.security.Key;
import java.security.PrivateKey;
import java.security.ProviderException;
import java.security.PublicKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.KeySpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPrivateCrtKeySpec;
import java.security.spec.RSAPrivateKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import sun.security.x509.X509Key;

/** Makes keys of RSA from numbers, from their encoding and from keys of the program. */
public final class RsaKeys {
    private RsaKeys() {
    }

    private static boolean isOurs(Key key) {
        return key instanceof RSAPublicKeyImpl || key instanceof RSAPrivateKeyImpl || key instanceof RSAPrivateCrtKeyImpl;
    }

    /** The key as one of these classes, for a KeyFactory. */
    public static Key translate(Key key) throws InvalidKeyException {
        if (key == null) throw new InvalidKeyException("Key must not be null");
        String name = key.getAlgorithm();
        if (!"RSA".equalsIgnoreCase(name)) throw new InvalidKeyException("Expected a RSA key, but got " + name);
        return isOurs(key) ? key : made(key);
    }

    /** The key as one of these classes, for a signature or a cipher. */
    public static Key of(Key key) throws InvalidKeyException {
        if (key == null) throw new InvalidKeyException("Key must not be null");
        if (isOurs(key)) return key;
        String name = key.getAlgorithm();
        boolean isPss = "RSASSA-PSS".equals(name);
        if (!isPss && !"RSA".equals(name)) throw new InvalidKeyException(new ProviderException(name == null ? "Key algorithm should not be null" : "Unsupported algorithm " + name));
        Key made = made(key);
        if (isPss && !(key instanceof RSAPublicKey) && !(key instanceof RSAPrivateKey)) throw new InvalidKeyException("Expected a RSASSA-PSS key, but got RSA");
        return made;
    }

    private static Key made(Key key) throws InvalidKeyException {
        if (key instanceof PublicKey) {
            if (key instanceof RSAPublicKey its) return RSAPublicKeyImpl.of(its.getModulus(), its.getPublicExponent());
            String format = key.getFormat();
            if (format == null) throw new NullPointerException("Cannot invoke \"String.hashCode()\" because \"<local4>\" is null");
            if (!format.equals("X.509")) throw new InvalidKeyException("Unsupported RSA PublicKey format: " + format);
            return publicKey(key.getEncoded());
        }
        if (key instanceof PrivateKey) {
            if (key instanceof RSAPrivateCrtKey its) return RSAPrivateCrtKeyImpl.of(its.getModulus(), its.getPublicExponent(), its.getPrivateExponent(), its.getPrimeP(), its.getPrimeQ(), its.getPrimeExponentP(), its.getPrimeExponentQ(), its.getCrtCoefficient());
            if (key instanceof RSAPrivateKey its) return RSAPrivateKeyImpl.of(its.getModulus(), its.getPrivateExponent());
            byte[] encoded = key.getEncoded();
            if (encoded == null || encoded.length == 0) throw new InvalidKeyException("Missing key encoding");
            try {
                String format = key.getFormat();
                if (format == null) throw new NullPointerException("Cannot invoke \"String.hashCode()\" because \"<local3>\" is null");
                if (!format.equals("PKCS#8")) throw new InvalidKeyException("Unsupported RSA Private(Crt)Key format: " + format);
                return RSAPrivateCrtKeyImpl.of(encoded.clone());
            } finally {
                // As in Java, the bytes that the key gave are gone.
                Arrays.fill(encoded, (byte) 0);
            }
        }
        throw new InvalidKeyException("Neither a public nor a private key");
    }

    private static PublicKey publicKey(byte[] encoded) throws InvalidKeyException {
        if (encoded == null || encoded.length == 0) throw new InvalidKeyException("Missing key encoding");
        return X509Key.ofKey(encoded, true);
    }

    private static void checkNone(AlgorithmParameterSpec params) throws InvalidKeyException {
        if (params != null) throw new InvalidKeyException(new ProviderException("null params expected for RSA"));
    }

    public static PublicKey generatePublic(KeySpec spec) throws InvalidKeySpecException {
        try {
            if (spec instanceof X509EncodedKeySpec its) return publicKey(its.getEncoded());
            if (spec instanceof RSAPublicKeySpec its) {
                checkNone(its.getParams());
                return RSAPublicKeyImpl.of(its.getModulus(), its.getPublicExponent());
            }
        } catch (InvalidKeyException e) {
            throw new InvalidKeySpecException(e);
        }
        throw new InvalidKeySpecException("Only RSAPublicKeySpec and X509EncodedKeySpec supported for RSA public keys");
    }

    public static PrivateKey generatePrivate(KeySpec spec) throws InvalidKeySpecException {
        try {
            if (spec instanceof PKCS8EncodedKeySpec its) {
                byte[] encoded = its.getEncoded();
                try {
                    return RSAPrivateCrtKeyImpl.of(encoded.clone());
                } finally {
                    Arrays.fill(encoded, (byte) 0);
                }
            }
            if (spec instanceof RSAPrivateKeySpec its) {
                checkNone(its.getParams());
                if (its instanceof RSAPrivateCrtKeySpec fast) return RSAPrivateCrtKeyImpl.of(fast.getModulus(), fast.getPublicExponent(), fast.getPrivateExponent(), fast.getPrimeP(), fast.getPrimeQ(), fast.getPrimeExponentP(), fast.getPrimeExponentQ(), fast.getCrtCoefficient());
                return RSAPrivateKeyImpl.of(its.getModulus(), its.getPrivateExponent());
            }
        } catch (InvalidKeyException e) {
            throw new InvalidKeySpecException(e);
        }
        throw new InvalidKeySpecException("Only RSAPrivate(Crt)KeySpec and PKCS8EncodedKeySpec supported for RSA private keys");
    }

    public static <T extends KeySpec> T spec(Key key, Class<T> keySpec) throws InvalidKeySpecException {
        if (key instanceof RSAPublicKey its) {
            if (keySpec.isAssignableFrom(RSAPublicKeySpec.class)) return keySpec.cast(new RSAPublicKeySpec(its.getModulus(), its.getPublicExponent()));
            if (keySpec.isAssignableFrom(X509EncodedKeySpec.class)) return keySpec.cast(new X509EncodedKeySpec(key.getEncoded()));
            throw new InvalidKeySpecException("KeySpec must be RSAPublicKeySpec or X509EncodedKeySpec for RSA public keys");
        }
        if (keySpec.isAssignableFrom(PKCS8EncodedKeySpec.class)) return keySpec.cast(new PKCS8EncodedKeySpec(key.getEncoded()));
        if (keySpec.isAssignableFrom(RSAPrivateCrtKeySpec.class)) {
            if (key instanceof RSAPrivateCrtKey its) return keySpec.cast(new RSAPrivateCrtKeySpec(its.getModulus(), its.getPublicExponent(), its.getPrivateExponent(), its.getPrimeP(), its.getPrimeQ(), its.getPrimeExponentP(), its.getPrimeExponentQ(), its.getCrtCoefficient()));
            if (!keySpec.isAssignableFrom(RSAPrivateKeySpec.class)) throw new InvalidKeySpecException("RSAPrivateCrtKeySpec can only be used with CRT keys");
            RSAPrivateKey its = (RSAPrivateKey) key;
            return keySpec.cast(new RSAPrivateKeySpec(its.getModulus(), its.getPrivateExponent()));
        }
        throw new InvalidKeySpecException("KeySpec must be RSAPrivate(Crt)KeySpec or PKCS8EncodedKeySpec for RSA private keys");
    }
}
