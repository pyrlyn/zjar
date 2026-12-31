package sun.security.pkcs12;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyFactory;
import java.security.KeyStoreException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.UnrecoverableKeyException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Arrays;
import sun.security.util.Der;
import sun.security.x509.Algorithm;

/** A private key in a key store. One of a file stays encrypted. One of the program is kept with a copy of its password, because nobody can write a key store. */
public final class HiddenKey {
    /** The way of the type JKS. */
    private static final String OLD = "1.3.6.1.4.1.42.2.17.1.1";
    private static final int DIGEST = 20;

    private final boolean isOld;
    private final byte[] bytes;
    /** Null for a key that is encrypted. */
    private final char[] password;

    private HiddenKey(boolean isOld, byte[] bytes, char[] password) {
        this.isOld = isOld;
        this.bytes = bytes;
        this.password = password;
    }

    static HiddenKey encrypted(boolean isOld, byte[] bytes) {
        return new HiddenKey(isOld, bytes, null);
    }

    /** For the type JKS. */
    public static HiddenKey old(Key key, char[] password) throws KeyStoreException {
        if (!(key instanceof PrivateKey)) throw new KeyStoreException("Cannot store non-PrivateKeys");
        if (password == null) throw new KeyStoreException("password can't be null");
        if (!"PKCS#8".equalsIgnoreCase(key.getFormat())) throw new KeyStoreException("Cannot get key bytes, not PKCS#8 encoded");
        byte[] bytes = key.getEncoded();
        if (bytes == null) throw new KeyStoreException("Cannot get key bytes, encoding not supported");
        return new HiddenKey(true, bytes, password.clone());
    }

    public static HiddenKey of(Key key, char[] password) throws KeyStoreException, UnrecoverableKeyException {
        if (!(key instanceof PrivateKey)) throw new KeyStoreException("Unsupported Key type");
        String format = key.getFormat();
        if (format == null) throw new NullPointerException("Cannot invoke \"String.equals(Object)\" because the return value of \"java.security.Key.getFormat()\" is null");
        if (!format.equals("PKCS#8") && !format.equals("PKCS8")) throw new KeyStoreException("Private key is not encodedas PKCS#8");
        try {
            password = isNone(password) ? new char[0] : password.clone();
            Secrets.check(password);
            byte[] bytes = key.getEncoded();
            if (bytes == null) throw new IllegalArgumentException("Null input buffer");
            return new HiddenKey(false, bytes, password);
        } catch (IOException | IllegalArgumentException e) {
            throw problem("Encrypt Private Key failed: ", e);
        }
    }

    /** What the type PKCS #12 takes for no password. */
    private static boolean isNone(char[] password) {
        return password == null || password.length == 0 || password.length == 1 && password[0] == 0;
    }

    private static UnrecoverableKeyException problem(String what, Exception e) {
        UnrecoverableKeyException problem = new UnrecoverableKeyException(what + e.getMessage());
        problem.initCause(e);
        return problem;
    }

    public Key get(char[] password) throws NoSuchAlgorithmException, UnrecoverableKeyException {
        if (isOld) {
            if (password == null) throw new UnrecoverableKeyException("Password must not be null");
            byte[] key;
            try {
                key = this.password == null ? decrypt(password) : Arrays.equals(password, this.password) ? bytes : null;
            } catch (IOException e) {
                throw new UnrecoverableKeyException("Private key not stored as PKCS #8 EncryptedPrivateKeyInfo");
            }
            if (key == null) throw new UnrecoverableKeyException("Cannot recover key");
            try {
                return make(key);
            } catch (IOException | GeneralSecurityException e) {
                throw new UnrecoverableKeyException("corrupt private key");
            }
        }
        try {
            byte[] key;
            try {
                key = open(password);
            } catch (IOException | GeneralSecurityException | NullPointerException e) {
                if (!isNone(password)) throw e;
                try {
                    // Some write an empty password as no letters, and some as the zero after them.
                    key = open(new char[1]);
                } catch (IOException | GeneralSecurityException other) {
                    throw e;
                }
            }
            return make(key);
        } catch (IOException | GeneralSecurityException | NullPointerException e) {
            throw problem("Get Key failed: ", e);
        }
    }

    private byte[] open(char[] password) throws IOException, GeneralSecurityException {
        if (password == null) throw new NullPointerException("Cannot read the array length because \"password\" is null");
        if (this.password == null) {
            Der value = new Der(bytes);
            return new Secrets(value.next(Der.SEQUENCE)).decrypt(value.next().bytes(), password);
        }
        Secrets.check(password);
        if (isNone(password) ? this.password.length > 0 : !Arrays.equals(password, this.password)) throw Secrets.wrong();
        return bytes;
    }

    private static Key make(byte[] bytes) throws IOException, GeneralSecurityException {
        Der key = new Der(bytes);
        if (key.size() != bytes.length) throw new IOException("extra data at the end");
        if (key.tag != Der.SEQUENCE) throw new IOException("invalid key format");
        key.next().number();
        Algorithm algorithm = Algorithm.of(key.next());
        String name = algorithm.name();
        if (!name.equals("RSA") && !name.equals("EC")) throw Der.stop("a private key for " + name);
        return KeyFactory.getInstance(name).generatePrivate(new PKCS8EncodedKeySpec(bytes));
    }

    /** Salt, then the key with a chain of digests over it, then a digest of the key. Null for a wrong password. */
    private byte[] decrypt(char[] password) throws IOException, NoSuchAlgorithmException {
        Der value = new Der(bytes);
        String id = value.next(Der.SEQUENCE).next().object();
        if (!id.equals(OLD)) throw Der.stop("a key store with a key by " + id);
        byte[] secret = value.next().bytes();
        if (secret.length < 2 * DIGEST) return null;
        byte[] letters = new byte[2 * password.length];
        for (int i = 0; i < password.length; i++) {
            letters[2 * i] = (byte) (password[i] >> 8);
            letters[2 * i + 1] = (byte) password[i];
        }
        MessageDigest digest = MessageDigest.getInstance("SHA");
        byte[] key = Arrays.copyOfRange(secret, DIGEST, secret.length - DIGEST);
        byte[] hash = Arrays.copyOf(secret, DIGEST);
        for (int i = 0; i < key.length; i++) {
            if (i % DIGEST == 0) {
                digest.update(letters);
                hash = digest.digest(hash);
            }
            key[i] ^= hash[i % DIGEST];
        }
        digest.update(letters);
        return MessageDigest.isEqual(digest.digest(key), Arrays.copyOfRange(secret, secret.length - DIGEST, secret.length)) ? key : null;
    }
}
