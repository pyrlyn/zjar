package javax.crypto;

import com.sun.crypto.provider.Providers;
import java.nio.ByteBuffer;
import java.security.DigestException;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.ProviderException;
import java.security.spec.AlgorithmParameterSpec;
import java.util.Arrays;
import java.util.Locale;
import sun.security.util.Der;

/** Without providers: the algorithms are HMAC (RFC 2104) with the digests of {@code MessageDigest}. */
public class Mac implements Cloneable {
    private final String algorithm;
    private MessageDigest digest;
    private final int block;
    /** Java looks for a provider with the first key, and only once. */
    private boolean isChosen;
    private boolean hasFailed;
    private boolean isReady;
    /** The key as a whole block, for the bytes before the text and before its digest. */
    private byte[] inner;
    private byte[] outer;

    private Mac(String algorithm, String digest, boolean isChosen) throws NoSuchAlgorithmException {
        this.algorithm = algorithm;
        this.digest = MessageDigest.getInstance(digest);
        this.isChosen = isChosen;
        block = switch (digest) {
            case "MD5", "SHA-1", "SHA-224", "SHA-256" -> 64;
            case "SHA3-224" -> 144;
            case "SHA3-256" -> 136;
            case "SHA3-384" -> 104;
            case "SHA3-512" -> 72;
            default -> 128;
        };
    }

    public static final Mac getInstance(String algorithm) throws NoSuchAlgorithmException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        String digest = digest(algorithm);
        if (digest == null) throw new NoSuchAlgorithmException("Algorithm " + algorithm + " not available");
        return new Mac(algorithm, digest, false);
    }

    public static final Mac getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        String digest = digest(algorithm);
        Providers.check(algorithm, provider, digest != null);
        return new Mac(algorithm, digest, true);
    }

    private static String digest(String algorithm) {
        String name = algorithm.toUpperCase(Locale.ENGLISH);
        if (name.startsWith("HMACPBESHA") || name.startsWith("PBEWITHHMACSHA") || name.equals("SSLMACMD5") || name.equals("SSLMACSHA1")) throw Der.stop("the Mac " + algorithm);
        return Providers.digest(algorithm);
    }

    public final String getAlgorithm() {
        return algorithm;
    }

    public final int getMacLength() {
        choose();
        return digest.getDigestLength();
    }

    private void choose() {
        if (hasFailed && !isChosen) throw new ProviderException("Could not construct MacSpi instance");
        isChosen = true;
    }

    public final void init(Key key) throws InvalidKeyException {
        try {
            start(key, null);
        } catch (InvalidAlgorithmParameterException e) {
            throw new InvalidKeyException("init() failed", e);
        }
    }

    public final void init(Key key, AlgorithmParameterSpec params) throws InvalidKeyException, InvalidAlgorithmParameterException {
        start(key, params);
    }

    private void start(Key key, AlgorithmParameterSpec params) throws InvalidKeyException, InvalidAlgorithmParameterException {
        if (!isChosen) {
            if (hasFailed || key == null || !"RAW".equals(key.getFormat())) {
                hasFailed = true;
                throw new InvalidKeyException("No installed provider supports this key: " + (key == null ? "(null)" : key.getClass().getName()));
            }
            hasFailed = true;
        }
        if (params != null) throw new InvalidAlgorithmParameterException("HMAC does not use parameters");
        if (!(key instanceof SecretKey)) throw new InvalidKeyException("Secret key expected");
        byte[] bytes = key.getEncoded();
        if (bytes == null) throw new InvalidKeyException("Missing key data");
        digest.reset();
        if (bytes.length > block) bytes = digest.digest(bytes);
        inner = Arrays.copyOf(bytes, block);
        outer = inner.clone();
        for (int i = 0; i < block; i++) {
            inner[i] ^= 0x36;
            outer[i] ^= 0x5C;
        }
        digest.update(inner);
        hasFailed = false;
        isChosen = true;
        isReady = true;
    }

    private void check() {
        choose();
        if (!isReady) throw new IllegalStateException("MAC not initialized");
    }

    public final void update(byte input) throws IllegalStateException {
        check();
        digest.update(input);
    }

    public final void update(byte[] input) throws IllegalStateException {
        check();
        if (input != null) digest.update(input, 0, input.length);
    }

    public final void update(byte[] input, int offset, int len) throws IllegalStateException {
        check();
        if (input == null) return;
        if (offset < 0 || len > input.length - offset || len < 0) throw new IllegalArgumentException("Bad arguments");
        digest.update(input, offset, len);
    }

    public final void update(ByteBuffer input) {
        check();
        if (input == null) throw new IllegalArgumentException("Buffer must not be null");
        digest.update(input);
    }

    public final byte[] doFinal() throws IllegalStateException {
        check();
        byte[] first = digest.digest();
        digest.update(outer);
        byte[] result = digest.digest(first);
        digest.update(inner);
        return result;
    }

    public final void doFinal(byte[] output, int outOffset) throws ShortBufferException, IllegalStateException {
        check();
        if (output == null || output.length - outOffset < digest.getDigestLength()) throw new ShortBufferException("Cannot store MAC in output buffer");
        byte[] mac = doFinal();
        System.arraycopy(mac, 0, output, outOffset, mac.length);
    }

    public final byte[] doFinal(byte[] input) throws IllegalStateException {
        check();
        update(input);
        return doFinal();
    }

    public final void reset() {
        choose();
        digest.reset();
        if (isReady) digest.update(inner);
    }

    public final Object clone() throws CloneNotSupportedException {
        choose();
        Mac copy = (Mac) super.clone();
        copy.digest = (MessageDigest) digest.clone();
        return copy;
    }
}
