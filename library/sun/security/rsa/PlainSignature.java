package sun.security.rsa;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.security.AlgorithmParameters;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.InvalidParameterException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SignatureException;
import java.security.SignatureSpi;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.AlgorithmParameterSpec;
import java.util.Arrays;
import javax.crypto.BadPaddingException;
import javax.crypto.IllegalBlockSizeException;
import sun.security.util.Der;
import sun.security.x509.Algorithm;

/** The signatures of PKCS #1, version 1.5 (RFC 8017, 8.2). Without a digest, the data itself is signed. */
public final class PlainSignature extends SignatureSpi {
    /** Two bytes at the start, eight of padding and a zero. */
    private static final int LEAST = 11;

    /** Null if there is no digest. */
    private final MessageDigest digest;
    /** What comes before the digest, and the same without the parameters, which Java accepts too. */
    private byte[] start;
    private byte[] otherStart;
    /** What is to be signed without a digest, but no more than one byte too much. */
    private final ByteArrayOutputStream waiting = new ByteArrayOutputStream();
    private RSAPublicKey publicKey;
    private RSAPrivateKey privateKey;
    private int size;
    /** Whether there was too much without a digest. As in Java, nothing works then until the next key. */
    private boolean isFull;

    /** The name of the digest is "NONE" if there is none. */
    public PlainSignature(String name) {
        if (name.equals("NONE")) {
            digest = null;
            return;
        }
        try {
            Algorithm algorithm = Algorithm.digest(name);
            digest = MessageDigest.getInstance(algorithm.name());
            int size = digest.getDigestLength();
            start = start(algorithm.encoded(), size);
            otherStart = start(Der.encode(Der.SEQUENCE, Der.object(algorithm.id)), size);
        } catch (NoSuchAlgorithmException | IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] start(byte[] algorithm, int size) {
        byte[] all = Der.encode(Der.SEQUENCE, algorithm, Der.encode(Der.BYTES, new byte[size]));
        return Arrays.copyOf(all, all.length - size);
    }

    private boolean isShort() {
        return digest != null && size < start.length + digest.getDigestLength() + LEAST;
    }

    /** As in Java, a key that is too short stays here. */
    private void begin(RSAPublicKey publicKey, RSAPrivateKey privateKey, BigInteger modulus) throws InvalidKeyException {
        this.publicKey = publicKey;
        this.privateKey = privateKey;
        size = Powers.size(modulus);
        isFull = false;
        reset();
        if (isShort()) throw new InvalidKeyException("Key is too short for this signature algorithm");
    }

    private void reset() {
        waiting.reset();
        if (digest != null) digest.reset();
    }

    @Override
    protected void engineInitVerify(PublicKey publicKey) throws InvalidKeyException {
        RSAPublicKey key = (RSAPublicKey) RsaKeys.of(publicKey);
        begin(key, null, key.getModulus());
    }

    @Override
    protected void engineInitSign(PrivateKey privateKey) throws InvalidKeyException {
        RSAPrivateKey key = (RSAPrivateKey) RsaKeys.of(privateKey);
        begin(null, key, key.getModulus());
    }

    @Override
    protected void engineUpdate(byte b) {
        engineUpdate(new byte[] {b}, 0, 1);
    }

    @Override
    protected void engineUpdate(byte[] b, int off, int len) {
        if (digest != null) digest.update(b, off, len);
        else waiting.write(b, off, Math.min(len, Math.max(size - LEAST + 1 - waiting.size(), 0)));
    }

    @Override
    protected void engineUpdate(ByteBuffer input) {
        if (digest != null) digest.update(input);
        else super.engineUpdate(input);
    }

    /** The whole block. */
    private byte[] block(byte[] start, byte[] end) {
        byte[] block = new byte[size];
        block[1] = 1;
        int from = size - start.length - end.length;
        Arrays.fill(block, 2, from - 1, (byte) -1);
        System.arraycopy(start, 0, block, from, start.length);
        System.arraycopy(end, 0, block, from + start.length, end.length);
        return block;
    }

    private void checkRoom(int length, int most) throws SignatureException {
        isFull |= length > most;
        if (isFull) throw new SignatureException("doFinal() failed", new IllegalBlockSizeException("Data must not be longer than " + most + " bytes"));
    }

    @Override
    protected byte[] engineSign() throws SignatureException {
        if (privateKey == null) throw new SignatureException("Missing private key");
        try {
            if (isShort()) throw new SignatureException("Could not sign data");
            if (digest == null) checkRoom(waiting.size(), size - LEAST);
            return Powers.close(privateKey, digest == null ? block(new byte[0], waiting.toByteArray()) : block(start, digest.digest()));
        } catch (BadPaddingException e) {
            throw new SignatureException(digest == null ? "doFinal() failed" : "Could not sign data", e);
        } finally {
            reset();
        }
    }

    @Override
    protected boolean engineVerify(byte[] sigBytes) throws SignatureException {
        if (publicKey == null) throw new SignatureException("Missing public key");
        int length = sigBytes.length;
        try {
            if (digest == null) {
                checkRoom(length, size);
                if (waiting.size() > size - LEAST) return false;
                byte[] block = new byte[size];
                System.arraycopy(sigBytes, 0, block, size - length, length);
                return MessageDigest.isEqual(Powers.open(publicKey, block), block(new byte[0], waiting.toByteArray()));
            }
            if (length != size) throw new SignatureException("Bad signature length: got " + length + " but was expecting " + size);
            if (isShort()) return false;
            byte[] end = digest.digest();
            byte[] block = Powers.open(publicKey, sigBytes);
            return MessageDigest.isEqual(block, block(start, end)) || MessageDigest.isEqual(block, block(otherStart, end));
        } catch (BadPaddingException e) {
            return false;
        } finally {
            reset();
        }
    }

    private void checkNone() {
        if (digest == null) throw new InvalidParameterException("Parameters not supported");
    }

    @Override
    @Deprecated
    protected void engineSetParameter(String param, Object value) {
        checkNone();
        throw new UnsupportedOperationException("setParameter() not supported");
    }

    @Override
    protected void engineSetParameter(AlgorithmParameterSpec params) throws InvalidAlgorithmParameterException {
        if (params == null) return;
        checkNone();
        throw new InvalidAlgorithmParameterException("No parameters accepted");
    }

    @Override
    @Deprecated
    protected Object engineGetParameter(String param) {
        checkNone();
        throw new UnsupportedOperationException("getParameter() not supported");
    }

    @Override
    protected AlgorithmParameters engineGetParameters() {
        if (digest == null) throw new UnsupportedOperationException();
        return null;
    }
}
