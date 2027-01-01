package sun.security.ec;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.security.AlgorithmParameters;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.ProviderException;
import java.security.PublicKey;
import java.security.SignatureException;
import java.security.SignatureSpi;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.InvalidParameterSpecException;
import java.util.Arrays;
import java.util.List;
import sun.security.util.Der;
import sun.security.util.NamedCurve;
import sun.security.util.SystemKeys;
import sun.security.x509.Algorithm;

/** The signatures with curves (FIPS 186-4, 6). The system makes and checks them. */
public final class EcSignature extends SignatureSpi {
    /** Null if the data is the digest itself. */
    private final MessageDigest digest;
    /** Such data, and how much of it. One more than there is room for means too much. */
    private final byte[] waiting = new byte[64];
    private int count;
    /** Whether a signature is the two numbers one after the other, and not in DER. */
    private final boolean isPlain;
    private ECPublicKeyImpl publicKey;
    private ECPrivateKeyImpl privateKey;
    private ECParameterSpec params;

    /** The name of the digest is "NONE" if there is none. */
    public EcSignature(String name, boolean isPlain) {
        this.isPlain = isPlain;
        try {
            digest = name.equals("NONE") ? null : MessageDigest.getInstance(Algorithm.nameOf(Algorithm.idOf(name)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The two numbers of a signature in DER, with the errors of Java. */
    private static BigInteger[] pair(byte[] sig) throws SignatureException {
        if (sig == null) throw new SignatureException("Invalid encoding for signature", new NullPointerException("Cannot read the array length because \"sig\" is null"));
        try {
            Der in = Der.strict(sig);
            if (in.tag != Der.SEQUENCE) throw new IOException("Not the correct tag");
            List<Der> parts = in.parts();
            if (parts.size() != 2 || in.size() != sig.length) throw new IOException("Invalid encoding for signature");
            return new BigInteger[] {number(parts.get(0)), number(parts.get(1))};
        } catch (IOException e) {
            throw new SignatureException("Invalid encoding for signature", e);
        }
    }

    private static BigInteger number(Der number) throws IOException {
        BigInteger value = number.integer();
        byte[] content = number.content();
        if (content.length > 1 && content[0] == 0 && content[1] >= 0) throw new IOException("Invalid encoding: redundant leading 0s");
        return value;
    }

    /** Refuses a signature that is not in DER. */
    public static void checkPair(byte[] signature) throws SignatureException {
        pair(signature);
    }

    private void begin(ECPublicKeyImpl publicKey, ECPrivateKeyImpl privateKey, NamedCurve curve) throws InvalidKeyException {
        if (params != null && !curve.isLike(params)) throw new InvalidKeyException("Key params does not match signature params");
        this.publicKey = publicKey;
        this.privateKey = privateKey;
        reset();
    }

    private void reset() {
        count = 0;
        if (digest != null) digest.reset();
    }

    @Override
    protected void engineInitVerify(PublicKey publicKey) throws InvalidKeyException {
        ECPublicKeyImpl key = (ECPublicKeyImpl) EcKeys.of(publicKey);
        begin(key, null, key.curve());
    }

    @Override
    protected void engineInitSign(PrivateKey privateKey) throws InvalidKeyException {
        ECPrivateKeyImpl key = (ECPrivateKeyImpl) EcKeys.of(privateKey);
        begin(null, key, key.curve());
    }

    @Override
    protected void engineUpdate(byte b) {
        if (digest != null) digest.update(b);
        else if (count >= waiting.length) count = waiting.length + 1;
        else waiting[count++] = b;
    }

    @Override
    protected void engineUpdate(byte[] b, int off, int len) {
        if (digest != null) {
            digest.update(b, off, len);
        } else if (count >= waiting.length) {
            count = waiting.length + 1;
        } else {
            System.arraycopy(b, off, waiting, count, len);
            count += len;
        }
    }

    @Override
    protected void engineUpdate(ByteBuffer input) {
        int size = input.remaining();
        if (digest != null) {
            digest.update(input);
        } else if (size >= waiting.length - count) {
            count = waiting.length + 1;
        } else {
            input.get(waiting, count, size);
            count += size;
        }
    }

    private byte[] digest() throws SignatureException {
        if (digest != null) return digest.digest();
        // As in Java, it is too long until the next key.
        if (count > waiting.length) throw new SignatureException("Message digest is too long");
        byte[] message = Arrays.copyOf(waiting, count);
        count = 0;
        return message;
    }

    private static void check(NamedCurve curve) throws SignatureException {
        if (!curve.isUsed()) throw new SignatureException("Curve not supported: " + curve);
    }

    @Override
    protected byte[] engineSign() throws SignatureException {
        byte[] message = digest();
        NamedCurve curve = privateKey.curve();
        check(curve);
        SystemKeys.check(appRandom);
        BigInteger s = new BigInteger(1, privateKey.bytes()).mod(curve.getOrder());
        if (s.signum() == 0) throw Der.stop("a signature with a key that is 0");
        // The system wants the public point too, but it does not look whether it is that of the number.
        int size = curve.size();
        byte[] key = new byte[1 + 3 * size];
        key[0] = 4;
        System.arraycopy(curve.bytes(curve.getGenerator().getAffineX()), 0, key, 1, size);
        System.arraycopy(curve.bytes(curve.getGenerator().getAffineY()), 0, key, 1 + size, size);
        System.arraycopy(curve.bytes(s), 0, key, 1 + 2 * size, size);
        byte[] signature = new byte[2 * size + 16];
        int length = SystemKeys.sign(key, message, signature);
        if (length < 0) throw new SignatureException("Could not sign data");
        signature = Arrays.copyOf(signature, length);
        if (!isPlain) return signature;
        byte[] plain = new byte[2 * size];
        BigInteger[] pair = pair(signature);
        System.arraycopy(curve.bytes(pair[0]), 0, plain, 0, size);
        System.arraycopy(curve.bytes(pair[1]), 0, plain, size, size);
        return plain;
    }

    @Override
    protected boolean engineVerify(byte[] sigBytes) throws SignatureException {
        NamedCurve curve = publicKey.curve();
        check(curve);
        int size = curve.size();
        BigInteger[] pair = isPlain ? null : pair(sigBytes);
        byte[] message = digest();
        if (isPlain) {
            if (sigBytes == null) throw new NullPointerException("Cannot read the array length because \"sig\" is null");
            if (sigBytes.length != 2 * size) return false;
            pair = new BigInteger[] {new BigInteger(1, sigBytes, 0, size), new BigInteger(1, sigBytes, size, size)};
        }
        for (BigInteger number : pair) if (number.signum() <= 0 || number.compareTo(curve.getOrder()) >= 0) return false;
        byte[] signature = Der.encode(Der.SEQUENCE, Der.encode(Der.INTEGER, pair[0].toByteArray()), Der.encode(Der.INTEGER, pair[1].toByteArray()));
        // The system cannot say it for a point that is not on the curve.
        return SystemKeys.verify(false, publicKey.point(), "ECDSASignatureDigestX962", message, signature) == 1;
    }

    @Override
    @Deprecated
    protected void engineSetParameter(String param, Object value) {
        throw new UnsupportedOperationException("setParameter() not supported");
    }

    @Override
    protected void engineSetParameter(AlgorithmParameterSpec params) throws InvalidAlgorithmParameterException {
        if (params != null && !(params instanceof ECParameterSpec)) throw new InvalidAlgorithmParameterException("No parameter accepted");
        ECParameterSpec its = (ECParameterSpec) params;
        NamedCurve curve = publicKey != null ? publicKey.curve() : privateKey != null ? privateKey.curve() : null;
        if (its != null && curve != null && !curve.isLike(its)) throw new InvalidAlgorithmParameterException("Signature params does not match key params");
        this.params = its;
    }

    @Override
    @Deprecated
    protected Object engineGetParameter(String param) {
        throw new UnsupportedOperationException("getParameter() not supported");
    }

    @Override
    protected AlgorithmParameters engineGetParameters() {
        if (params == null) return null;
        try {
            AlgorithmParameters made = AlgorithmParameters.getInstance("EC");
            made.init(params);
            return made;
        } catch (NoSuchAlgorithmException | InvalidParameterSpecException e) {
            throw new ProviderException("Error retrieving EC parameters", e);
        }
    }
}
