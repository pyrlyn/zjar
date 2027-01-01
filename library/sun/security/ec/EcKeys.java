package sun.security.ec;

import java.security.InvalidKeyException;
import java.security.Key;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.InvalidParameterSpecException;
import java.security.spec.KeySpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import sun.security.util.NamedCurve;
import sun.security.x509.X509Key;

/** Makes keys of curves from numbers, from their encoding and from keys of the program. */
public final class EcKeys {
    private EcKeys() {
    }

    static NamedCurve curve(ECParameterSpec params) throws InvalidKeyException {
        NamedCurve curve = NamedCurve.of(params);
        if (curve == null) throw new InvalidKeyException("EC parameters error", new InvalidParameterSpecException("Not a supported curve: " + params));
        return curve;
    }

    /** The key as one of these classes. */
    public static Key of(Key key) throws InvalidKeyException {
        if (key == null) throw new InvalidKeyException("Key must not be null");
        if (key instanceof ECPublicKeyImpl || key instanceof ECPrivateKeyImpl) return key;
        String keyAlg = key.getAlgorithm();
        if (!keyAlg.equals("EC")) throw new InvalidKeyException("Not an EC key: " + keyAlg);
        if (key instanceof PublicKey) {
            if (key instanceof ECPublicKey its) return ECPublicKeyImpl.of(its.getW(), its.getParams());
            if (!"X.509".equals(key.getFormat())) throw new InvalidKeyException("Public keys must be instance of ECPublicKey or have X.509 encoding");
            return publicKey(key.getEncoded());
        }
        if (key instanceof PrivateKey) {
            if (key instanceof ECPrivateKey its) return ECPrivateKeyImpl.of(its.getS(), its.getParams());
            if (!"PKCS#8".equals(key.getFormat())) throw new InvalidKeyException("Private keys must be instance of ECPrivateKey or have PKCS#8 encoding");
            return privateKey(key.getEncoded());
        }
        throw new InvalidKeyException("Neither a public nor a private key");
    }

    private static PublicKey publicKey(byte[] buf) throws InvalidKeyException {
        return X509Key.ofKey(Arrays.copyOf(buf, buf.length), false);
    }

    private static PrivateKey privateKey(byte[] a) throws InvalidKeyException {
        byte[] encoded = Arrays.copyOf(a, a.length);
        // As in Java, the bytes that the key gave are gone.
        Arrays.fill(a, (byte) 0);
        return ECPrivateKeyImpl.of(encoded);
    }

    public static PublicKey generatePublic(KeySpec spec) throws InvalidKeySpecException {
        try {
            if (spec instanceof X509EncodedKeySpec its) return publicKey(its.getEncoded());
            if (spec instanceof ECPublicKeySpec its) return ECPublicKeyImpl.of(its.getW(), its.getParams());
        } catch (InvalidKeyException e) {
            throw new InvalidKeySpecException(e);
        }
        throw new InvalidKeySpecException("Only ECPublicKeySpec and X509EncodedKeySpec supported for EC public keys");
    }

    public static PrivateKey generatePrivate(KeySpec spec) throws InvalidKeySpecException {
        try {
            if (spec instanceof PKCS8EncodedKeySpec its) return privateKey(its.getEncoded());
            if (spec instanceof ECPrivateKeySpec its) return ECPrivateKeyImpl.of(its.getS(), its.getParams());
        } catch (InvalidKeyException e) {
            throw new InvalidKeySpecException(e);
        }
        throw new InvalidKeySpecException("Only ECPrivateKeySpec and PKCS8EncodedKeySpec supported for EC private keys");
    }

    public static <T extends KeySpec> T spec(Key key, Class<T> keySpec) throws InvalidKeySpecException {
        if (key instanceof ECPublicKey its) {
            if (keySpec.isAssignableFrom(ECPublicKeySpec.class)) return keySpec.cast(new ECPublicKeySpec(its.getW(), its.getParams()));
            if (keySpec.isAssignableFrom(X509EncodedKeySpec.class)) return keySpec.cast(new X509EncodedKeySpec(key.getEncoded()));
            throw new InvalidKeySpecException("KeySpec must be ECPublicKeySpec or X509EncodedKeySpec for EC public keys");
        }
        ECPrivateKey its = (ECPrivateKey) key;
        if (keySpec.isAssignableFrom(PKCS8EncodedKeySpec.class)) return keySpec.cast(new PKCS8EncodedKeySpec(key.getEncoded()));
        if (keySpec.isAssignableFrom(ECPrivateKeySpec.class)) return keySpec.cast(new ECPrivateKeySpec(its.getS(), its.getParams()));
        throw new InvalidKeySpecException("KeySpec must be ECPrivateKeySpec or PKCS8EncodedKeySpec for EC private keys");
    }
}
