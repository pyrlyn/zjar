package javax.crypto;

import com.sun.crypto.provider.BlockWork;
import com.sun.crypto.provider.CipherWork;
import com.sun.crypto.provider.GaloisWork;
import com.sun.crypto.provider.Providers;
import com.sun.crypto.provider.RsaWork;
import java.nio.ByteBuffer;
import java.nio.ReadOnlyBufferException;
import java.security.AlgorithmParameters;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.InvalidParameterException;
import java.security.Key;
import java.security.KeyFactory;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.ProviderException;
import java.security.SecureRandom;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.crypto.spec.SecretKeySpec;
import sun.security.util.Der;

/** Without providers: the ciphers are AES, with ECB, CBC, CTR and GCM, and RSA. */
public class Cipher {
    public static final int ENCRYPT_MODE = 1;
    public static final int DECRYPT_MODE = 2;
    public static final int WRAP_MODE = 3;
    public static final int UNWRAP_MODE = 4;
    public static final int PUBLIC_KEY = 1;
    public static final int PRIVATE_KEY = 2;
    public static final int SECRET_KEY = 3;

    private static final byte[] NOTHING = new byte[0];
    /** Those of Java that are not here, without the ones with a password. */
    private static final List<String> OTHERS = List.of("AESWRAP", "AESWRAP_128", "AESWRAP_192", "AESWRAP_256", "AESWRAPPAD", "AESWRAPPAD_128", "AESWRAPPAD_192", "AESWRAPPAD_256", "ARCFOUR", "RC4", "BLOWFISH", "CHACHA20", "CHACHA20-POLY1305", "DES", "DESEDE", "TRIPLEDES", "DESEDEWRAP", "RC2", "1.2.840.113549.1.9.16.3.18", "1.2.840.113549.3.4");

    private final String transformation;
    private final CipherWork work;
    /** Java looks for a provider with the first key, and only once. */
    private boolean isChosen;
    private boolean hasFailed;
    private boolean isReady;
    /** That of the last key that was right. */
    private int mode;

    private Cipher(String transformation, CipherWork work, boolean isChosen) {
        this.transformation = transformation;
        this.work = work;
        this.isChosen = isChosen;
    }

    public static final Cipher getInstance(String transformation) throws NoSuchAlgorithmException, NoSuchPaddingException {
        if (transformation == null || transformation.isEmpty()) throw new NoSuchAlgorithmException("Null or empty transformation");
        String[] parts = split(transformation);
        String only = wrongPadding(parts);
        if (only != null) throw new NoSuchAlgorithmException("Cannot find any provider supporting " + transformation, new NoSuchPaddingException(only));
        CipherWork work = find(transformation, parts);
        if (work == null) throw new NoSuchAlgorithmException("Cannot find any provider supporting " + transformation);
        return new Cipher(transformation, work, false);
    }

    public static final Cipher getInstance(String transformation, String provider) throws NoSuchAlgorithmException, NoSuchProviderException, NoSuchPaddingException {
        if (transformation == null || transformation.isEmpty()) throw new NoSuchAlgorithmException("Null or empty transformation");
        boolean isOurs = Providers.isOurs(provider, true);
        String[] parts = split(transformation);
        if (isOurs) {
            String only = wrongPadding(parts);
            if (only != null) throw new NoSuchPaddingException(only);
            CipherWork work = find(transformation, parts);
            if (work != null) return new Cipher(transformation, work, true);
            boolean isMode = parts[0].equals("RSA") ? parts[1].isEmpty() || parts[1].equals("ECB") : parts[0].equals("AES") && !parts[1].equals("GCM") && isMode(parts[1]);
            if (isMode) throw new NoSuchPaddingException("Padding not supported: " + parts[3]);
        }
        throw new NoSuchAlgorithmException("No such algorithm: " + transformation);
    }

    /** The algorithm, the mode and the padding in capital letters, and the padding as it is written. What is not said is empty. */
    private static String[] split(String transformation) throws NoSuchAlgorithmException {
        List<String> parts = new ArrayList<>();
        String rest = transformation;
        while (parts.size() < 3 && !isSlashes(rest)) {
            while (rest.charAt(0) == '/') rest = rest.substring(1);
            int end = rest.indexOf('/');
            if (end < 0) end = rest.length();
            parts.add(rest.substring(0, end).trim());
            rest = rest.substring(end);
        }
        if (!parts.isEmpty() && parts.size() != 2 && parts.get(0).isEmpty()) throw new NoSuchAlgorithmException("Invalid transformation:algorithm not specified-" + transformation);
        if (parts.size() == 1) return new String[] {parts.get(0).toUpperCase(Locale.ENGLISH), "", "", ""};
        if (parts.size() < 3) throw new NoSuchAlgorithmException("Invalid transformation format:" + transformation);
        // The rest belongs to the padding, since a name such as "SHA-512/256" may be in it.
        String padding = isSlashes(rest) ? parts.get(2) : parts.get(2) + rest;
        return new String[] {parts.get(0).toUpperCase(Locale.ENGLISH), parts.get(1).toUpperCase(Locale.ENGLISH), padding.toUpperCase(Locale.ENGLISH), padding};
    }

    private static boolean isSlashes(String text) {
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) != '/') return false;
        return true;
    }

    /** Java says why only of these. */
    private static String wrongPadding(String[] parts) {
        if (!parts[0].equals("AES") || !parts[1].equals("CTR") && !parts[1].equals("CTS")) return null;
        return parts[2].equals("PKCS5PADDING") || parts[2].equals("ISO10126PADDING") ? parts[1] + " mode must be used with NoPadding" : null;
    }

    private static boolean isMode(String mode) {
        switch (mode) {
            case "ECB", "CBC", "CTR", "GCM", "CTS", "PCBC", "KW", "KWP", "CFB", "OFB": return true;
            default:
        }
        if (!mode.startsWith("CFB") && !mode.startsWith("OFB")) return false;
        try {
            int bits = Integer.parseInt(mode.substring(3));
            return bits > 0 && bits % 8 == 0 && bits <= 128;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static CipherWork find(String transformation, String[] parts) {
        String name = parts[0].startsWith("OID.") ? parts[0].substring(4) : parts[0];
        if (OTHERS.contains(name) || Providers.isPassword(name)) throw Der.stop("the cipher " + transformation);
        String mode = parts[1];
        String padding = parts[2];
        if (parts[0].equals("RSA")) return mode.isEmpty() || mode.equals("ECB") ? rsa(parts[3], padding) : null;
        int size = 0;
        if (name.startsWith("2.16.840.1.101.3.4.1.")) {
            // The number says the size of the key and the mode.
            int number;
            try {
                number = Integer.parseInt(name.substring(21));
            } catch (NumberFormatException e) {
                return null;
            }
            String of = switch (number % 20) {
                case 1 -> "ECB";
                case 2 -> "CBC";
                case 3 -> "OFB";
                case 4 -> "CFB";
                case 5 -> "KW";
                case 6 -> "GCM";
                case 8 -> "KWP";
                default -> "";
            };
            if (of.isEmpty() || number > 48 || !mode.isEmpty() || !padding.isEmpty() || !name.endsWith("." + number)) return null;
            size = 16 + number / 20 * 8;
            mode = of;
            padding = "NOPADDING";
        } else if (name.equals("AES_128") || name.equals("AES_192") || name.equals("AES_256")) {
            size = Integer.parseInt(name.substring(4)) / 8;
            boolean isWrap = mode.equals("KW") && padding.equals("PKCS5PADDING");
            if (!isMode(mode) || mode.equals("CTR") || mode.equals("CTS") || mode.equals("PCBC") || mode.length() > 3 || !padding.equals("NOPADDING") && !isWrap) return null;
        } else if (!name.equals("AES") && !name.equals("2.16.840.1.101.3.4.1")) {
            return null;
        }
        if (mode.isEmpty()) mode = "ECB";
        if (!isMode(mode)) return null;
        boolean isPadded = false;
        switch (mode) {
            case "GCM", "KW", "KWP":
                if (!padding.equals("NOPADDING") && !(mode.equals("KW") && padding.equals("PKCS5PADDING"))) return null;
                break;
            case "CTR", "CTS":
                if (!padding.isEmpty() && !padding.equals("NOPADDING")) return null;
                break;
            default:
                if (padding.equals("ISO10126PADDING")) throw Der.stop("the cipher " + transformation);
                isPadded = !padding.equals("NOPADDING");
                if (isPadded && !padding.isEmpty() && !padding.equals("PKCS5PADDING")) return null;
        }
        return switch (mode) {
            case "ECB" -> new BlockWork(size, BlockWork.ALONE, isPadded);
            case "CBC" -> new BlockWork(size, BlockWork.CHAINED, isPadded);
            case "CTR" -> new BlockWork(size, BlockWork.COUNTED, false);
            case "GCM" -> new GaloisWork(size);
            default -> throw Der.stop("the cipher " + transformation);
        };
    }

    /** The digest of OAEP is named as the program writes it. */
    private static CipherWork rsa(String written, String padding) {
        switch (padding) {
            case "", "PKCS1PADDING": return new RsaWork(true, null);
            case "NOPADDING": return new RsaWork(false, null);
            case "OAEPPADDING": return new RsaWork(true, "SHA-1");
            default:
        }
        if (!padding.startsWith("OAEPWITH") || !padding.endsWith("ANDMGF1PADDING") || padding.length() < 22) return null;
        String digest = padding.substring(8, padding.length() - 14);
        return switch (digest) {
            case "MD5", "SHA1", "SHA-1", "SHA-224", "SHA-256", "SHA-384", "SHA-512", "SHA-512/224", "SHA-512/256" -> new RsaWork(true, written.substring(8, 8 + digest.length()));
            default -> null;
        };
    }

    public final String getAlgorithm() {
        return transformation;
    }

    private void choose() {
        if (hasFailed && !isChosen) throw new ProviderException("Could not construct CipherSpi instance");
        isChosen = true;
    }

    public final int getBlockSize() {
        choose();
        return work.blockSize();
    }

    public final int getOutputSize(int inputLen) {
        if (!isReady) throw new IllegalStateException("Cipher not initialized");
        if (inputLen < 0) throw new IllegalArgumentException("Input size must be equal to or greater than zero");
        return work.outputSize(inputLen);
    }

    public final byte[] getIV() {
        choose();
        return work.first();
    }

    public final AlgorithmParameters getParameters() {
        choose();
        return work.parameters();
    }

    public final void init(int opmode, Key key) throws InvalidKeyException {
        init(opmode, key, (SecureRandom) null);
    }

    public final void init(int opmode, Key key, SecureRandom random) throws InvalidKeyException {
        begin(opmode, key);
        work.init(isForward(opmode), key, random);
        done(opmode);
    }

    public final void init(int opmode, Key key, AlgorithmParameterSpec params) throws InvalidKeyException, InvalidAlgorithmParameterException {
        init(opmode, key, params, null);
    }

    public final void init(int opmode, Key key, AlgorithmParameterSpec params, SecureRandom random) throws InvalidKeyException, InvalidAlgorithmParameterException {
        begin(opmode, key);
        work.init(isForward(opmode), key, params, random);
        done(opmode);
    }

    public final void init(int opmode, Key key, AlgorithmParameters params) throws InvalidKeyException, InvalidAlgorithmParameterException {
        init(opmode, key, params, null);
    }

    public final void init(int opmode, Key key, AlgorithmParameters params, SecureRandom random) throws InvalidKeyException, InvalidAlgorithmParameterException {
        begin(opmode, key);
        work.init(isForward(opmode), key, params, random);
        done(opmode);
    }

    private static boolean isForward(int mode) {
        return mode == ENCRYPT_MODE || mode == WRAP_MODE;
    }

    private void begin(int opmode, Key key) throws InvalidKeyException {
        isReady = false;
        if (opmode < ENCRYPT_MODE || opmode > UNWRAP_MODE) throw new InvalidParameterException("Invalid operation mode");
        if (isChosen) return;
        boolean isWrong = hasFailed || !(work instanceof RsaWork ? key instanceof RSAPublicKey || key instanceof RSAPrivateKey : key != null && "RAW".equals(key.getFormat()));
        hasFailed = true;
        if (isWrong) throw new InvalidKeyException("No installed provider supports this key: " + (key == null ? "(null)" : key.getClass().getName()));
    }

    private void done(int opmode) {
        hasFailed = false;
        isChosen = true;
        mode = opmode;
        isReady = true;
    }

    private void check() {
        if (!isReady) throw new IllegalStateException("Cipher not initialized");
        if (mode != ENCRYPT_MODE && mode != DECRYPT_MODE) throw new IllegalStateException("Cipher not initialized for encryption/decryption");
    }

    private static void check(byte[] input, int offset, int len) {
        if (input == null || offset < 0 || len > input.length - offset || len < 0) throw new IllegalArgumentException("Bad arguments");
    }

    public final byte[] update(byte[] input) {
        check();
        if (input == null) throw new IllegalArgumentException("Null input buffer");
        return update(input, 0, input.length);
    }

    public final byte[] update(byte[] input, int inputOffset, int inputLen) {
        check();
        check(input, inputOffset, inputLen);
        if (inputLen == 0) return null;
        try {
            return work.update(input, inputOffset, inputLen, Integer.MAX_VALUE);
        } catch (ShortBufferException e) {
            throw new IllegalStateException(e);
        }
    }

    public final int update(byte[] input, int inputOffset, int inputLen, byte[] output) throws ShortBufferException {
        return update(input, inputOffset, inputLen, output, 0);
    }

    public final int update(byte[] input, int inputOffset, int inputLen, byte[] output, int outputOffset) throws ShortBufferException {
        check();
        if (outputOffset < 0) throw new IllegalArgumentException("Bad arguments");
        check(input, inputOffset, inputLen);
        if (inputLen == 0) return 0;
        if (work instanceof RsaWork) {
            // It makes nothing, wherever that should go.
            work.update(input, inputOffset, inputLen, 0);
            return 0;
        }
        byte[] made = work.update(input, inputOffset, inputLen, output == null && !(work instanceof GaloisWork) ? 0 : output.length - outputOffset);
        System.arraycopy(made, 0, output, outputOffset, made.length);
        return made.length;
    }

    public final int update(ByteBuffer input, ByteBuffer output) throws ShortBufferException {
        check(input, output);
        byte[] made = work.updateBuffer(peek(input), output.remaining());
        input.position(input.limit());
        output.put(made);
        return made.length;
    }

    private void check(ByteBuffer input, ByteBuffer output) {
        check();
        if (input == null || output == null) throw new IllegalArgumentException("Buffers must not be null");
        if (input == output) throw new IllegalArgumentException("Input and output buffers must not be the same object, consider using buffer.duplicate()");
        if (output.isReadOnly()) throw new ReadOnlyBufferException();
    }

    private static byte[] peek(ByteBuffer input) {
        byte[] bytes = new byte[input.remaining()];
        input.duplicate().get(bytes);
        return bytes;
    }

    public final byte[] doFinal() throws IllegalBlockSizeException, BadPaddingException {
        check();
        return work.end(NOTHING);
    }

    /** For the streams. */
    byte[] end(byte[] input, int offset, int len, int room) throws ShortBufferException, IllegalBlockSizeException, BadPaddingException {
        check();
        return work.end(input == null ? NOTHING : input, offset, len, room);
    }

    public final int doFinal(byte[] output, int outputOffset) throws IllegalBlockSizeException, ShortBufferException, BadPaddingException {
        check();
        if (output == null || outputOffset < 0) throw new IllegalArgumentException("Bad arguments");
        return end(NOTHING, 0, 0, output, outputOffset);
    }

    private int end(byte[] input, int offset, int len, byte[] output, int outputOffset) throws ShortBufferException, IllegalBlockSizeException, BadPaddingException {
        if (output == null && work instanceof RsaWork) throw new NullPointerException("Cannot read the array length because \"out\" is null");
        byte[] made = work.end(input, offset, len, output.length - outputOffset);
        System.arraycopy(made, 0, output, outputOffset, made.length);
        return made.length;
    }

    public final byte[] doFinal(byte[] input) throws IllegalBlockSizeException, BadPaddingException {
        check();
        if (input == null) throw new IllegalArgumentException("Null input buffer");
        return work.end(input);
    }

    public final byte[] doFinal(byte[] input, int inputOffset, int inputLen) throws IllegalBlockSizeException, BadPaddingException {
        check();
        check(input, inputOffset, inputLen);
        try {
            return work.end(input, inputOffset, inputLen, Integer.MAX_VALUE);
        } catch (ShortBufferException e) {
            throw new IllegalStateException(e);
        }
    }

    public final int doFinal(byte[] input, int inputOffset, int inputLen, byte[] output) throws ShortBufferException, IllegalBlockSizeException, BadPaddingException {
        return doFinal(input, inputOffset, inputLen, output, 0);
    }

    public final int doFinal(byte[] input, int inputOffset, int inputLen, byte[] output, int outputOffset) throws ShortBufferException, IllegalBlockSizeException, BadPaddingException {
        check();
        if (outputOffset < 0) throw new IllegalArgumentException("Bad arguments");
        check(input, inputOffset, inputLen);
        return end(input, inputOffset, inputLen, output, outputOffset);
    }

    public final int doFinal(ByteBuffer input, ByteBuffer output) throws ShortBufferException, IllegalBlockSizeException, BadPaddingException {
        check(input, output);
        byte[] made;
        try {
            made = work.endBuffer(peek(input), output.remaining());
        } catch (IllegalBlockSizeException | BadPaddingException e) {
            // Java copies the bytes before unless it may use the array of the buffer.
            if (!(work instanceof GaloisWork) && !input.hasArray()) input.position(input.limit());
            throw e;
        }
        input.position(input.limit());
        output.put(made);
        return made.length;
    }

    public final byte[] wrap(Key key) throws IllegalBlockSizeException, InvalidKeyException {
        if (!isReady || mode != WRAP_MODE) throw new IllegalStateException(!isReady ? "Cipher not initialized" : "Cipher not initialized for wrapping keys");
        try {
            return work.wrap(key.getEncoded());
        } catch (BadPaddingException e) {
            throw new IllegalStateException(e);
        }
    }

    public final Key unwrap(byte[] wrappedKey, String wrappedKeyAlgorithm, int wrappedKeyType) throws InvalidKeyException, NoSuchAlgorithmException {
        if (!isReady || mode != UNWRAP_MODE) throw new IllegalStateException(!isReady ? "Cipher not initialized" : "Cipher not initialized for unwrapping keys");
        if (wrappedKeyType < PUBLIC_KEY || wrappedKeyType > SECRET_KEY) throw new InvalidParameterException("Invalid key type");
        byte[] encoded = work.unwrap(wrappedKey, wrappedKeyAlgorithm);
        if (wrappedKeyType == SECRET_KEY) return new SecretKeySpec(encoded, wrappedKeyAlgorithm);
        KeyFactory factory;
        try {
            factory = KeyFactory.getInstance(wrappedKeyAlgorithm);
        } catch (NoSuchAlgorithmException e) {
            throw new NoSuchAlgorithmException("No installed providers can create keys for the " + wrappedKeyAlgorithm + "algorithm");
        }
        boolean isPublic = wrappedKeyType == PUBLIC_KEY;
        try {
            return isPublic ? factory.generatePublic(new X509EncodedKeySpec(encoded)) : factory.generatePrivate(new PKCS8EncodedKeySpec(encoded));
        } catch (InvalidKeySpecException e) {
            throw new InvalidKeyException("Cannot construct " + (isPublic ? "public" : "private") + " key", e);
        }
    }

    public static final int getMaxAllowedKeyLength(String transformation) throws NoSuchAlgorithmException {
        checkLimit(transformation);
        return Integer.MAX_VALUE;
    }

    public static final AlgorithmParameterSpec getMaxAllowedParameterSpec(String transformation) throws NoSuchAlgorithmException {
        checkLimit(transformation);
        return null;
    }

    private static void checkLimit(String transformation) throws NoSuchAlgorithmException {
        if (transformation == null) throw new NullPointerException();
        split(transformation);
    }

    public final void updateAAD(byte[] src) {
        check();
        if (src == null) throw new IllegalArgumentException("src buffer is null");
        updateAAD(src, 0, src.length);
    }

    public final void updateAAD(byte[] src, int offset, int len) {
        check();
        check(src, offset, len);
        if (len > 0) work.more(src, offset, len);
    }

    public final void updateAAD(ByteBuffer src) {
        check();
        if (src == null) throw new IllegalArgumentException("src ByteBuffer is null");
        if (!src.hasRemaining()) return;
        byte[] bytes = peek(src);
        // For GCM Java copies the bytes before it looks at the state, unless it may use the array of the buffer.
        if (work instanceof GaloisWork && !src.hasArray()) src.position(src.limit());
        work.more(bytes, 0, bytes.length);
        src.position(src.limit());
    }

    public String toString() {
        String what = switch (mode) {
            case ENCRYPT_MODE -> "encryption";
            case DECRYPT_MODE -> "decryption";
            case WRAP_MODE -> "key wrapping";
            case UNWRAP_MODE -> "key unwrapping";
            default -> "not initialized";
        };
        return "Cipher." + transformation + ", mode: " + what + ", algorithm from: " + (isChosen ? "SunJCE" : "(no provider)");
    }
}
