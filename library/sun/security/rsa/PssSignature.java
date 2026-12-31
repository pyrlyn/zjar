package sun.security.rsa;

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
import java.security.SecureRandom;
import java.security.SignatureException;
import java.security.SignatureSpi;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.InvalidParameterSpecException;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PSSParameterSpec;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import javax.crypto.BadPaddingException;
import sun.security.x509.Algorithm;

/** The signatures with a salt (RFC 8017, 8.1). */
public final class PssSignature extends SignatureSpi {
    private static final List<String> DIGESTS = List.of("SHA-1", "SHA-224", "SHA-256", "SHA-384", "SHA-512", "SHA-512/224", "SHA-512/256", "SHA3-224", "SHA3-256", "SHA3-384", "SHA3-512");

    private RSAPublicKey publicKey;
    private RSAPrivateKey privateKey;
    /** Null until they are set. */
    private PSSParameterSpec params;
    private MessageDigest digest;
    /** Whether the digest has seen something. */
    private boolean isBusy;

    /** How many bytes the modulus of the key has to have. */
    private static void checkSize(BigInteger modulus, PSSParameterSpec params) throws InvalidKeyException {
        String name = params.getDigestAlgorithm();
        String id = Algorithm.idOf(name);
        String its = id == null || name.toUpperCase(Locale.ENGLISH).startsWith("OID.") ? null : Algorithm.nameOf(id);
        if (its == null || its.equals(id)) throw new ProviderException("Unrecognized digest algo: " + name);
        if (!DIGESTS.contains(its)) throw new ProviderException("Unsupported digest algo: " + name);
        int size = 2 + params.getSaltLength() + (its.equals("SHA-1") ? 160 : Integer.parseInt(its.substring(its.length() - 3))) / 8;
        if (Powers.size(modulus) < size) throw new InvalidKeyException("Key is too short, need min " + size + " bytes");
    }

    private void begin(RSAPublicKey publicKey, RSAPrivateKey privateKey, BigInteger modulus) throws InvalidKeyException {
        if (params != null) checkSize(modulus, params);
        this.publicKey = publicKey;
        this.privateKey = privateKey;
        reset();
    }

    private void reset() {
        if (digest != null) digest.reset();
        isBusy = false;
    }

    @Override
    protected void engineInitVerify(PublicKey publicKey) throws InvalidKeyException {
        if (!(publicKey instanceof RSAPublicKey key)) throw new InvalidKeyException("key must be RSAPublicKey");
        begin(key, null, key.getModulus());
    }

    @Override
    protected void engineInitSign(PrivateKey privateKey) throws InvalidKeyException {
        if (!(privateKey instanceof RSAPrivateKey key)) throw new InvalidKeyException("key must be RSAPrivateKey");
        if (key instanceof RSAPrivateCrtKey fast) {
            for (BigInteger number : List.of(fast.getPublicExponent(), fast.getPrimeP(), fast.getPrimeQ(), fast.getPrimeExponentP(), fast.getPrimeExponentQ(), fast.getCrtCoefficient())) if (number.signum() == 0) throw new InvalidKeyException("Some of the CRT-specific components are not available");
        }
        begin(null, key, key.getModulus());
    }

    private void checkReady() throws SignatureException {
        if (params == null) throw new SignatureException("Parameters required for RSASSA-PSS signatures");
    }

    @Override
    protected void engineUpdate(byte b) throws SignatureException {
        checkReady();
        digest.update(b);
        isBusy = true;
    }

    @Override
    protected void engineUpdate(byte[] b, int off, int len) throws SignatureException {
        checkReady();
        digest.update(b, off, len);
        isBusy = true;
    }

    @Override
    protected void engineUpdate(ByteBuffer input) {
        try {
            checkReady();
        } catch (SignatureException e) {
            throw new RuntimeException(e.getMessage());
        }
        digest.update(input);
        isBusy = true;
    }

    private byte[] digest() {
        isBusy = false;
        return digest.digest();
    }

    /** The mask of a value over the start of a block. */
    private void mask(byte[] block, int size, byte[] value) throws IOException {
        AlgorithmParameterSpec its = params.getMGFParameters();
        String name = its == null ? digest.getAlgorithm() : ((MGF1ParameterSpec) its).getDigestAlgorithm();
        MessageDigest mask;
        try {
            mask = MessageDigest.getInstance(name);
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e.toString());
        }
        int at = 0;
        for (int i = 0; at < size; i++) {
            mask.update(value);
            for (byte part : mask.digest(new byte[] {(byte) (i >> 24), (byte) (i >> 16), (byte) (i >> 8), (byte) i})) if (at < size) block[at++] ^= part;
        }
    }

    private byte[] hash(byte[] message, byte[] salt) {
        digest.update(new byte[8]);
        digest.update(message);
        return digest.digest(salt);
    }

    @Override
    protected byte[] engineSign() throws SignatureException {
        checkReady();
        byte[] message = digest();
        try {
            byte[] salt = new byte[params.getSaltLength()];
            if (salt.length > 0) (appRandom == null ? new SecureRandom() : appRandom).nextBytes(salt);
            BigInteger modulus = privateKey.getModulus();
            byte[] block = new byte[Powers.size(modulus)];
            // The block has one bit less than the modulus.
            int bits = modulus.bitLength() - 1;
            int size = (bits + 7) / 8;
            byte[] hash = hash(message, salt);
            int rest = size - hash.length - 1;
            if (rest < salt.length + 1) throw new BadPaddingException("Key is too short, need min " + (salt.length + hash.length + 2) + " bytes");
            byte[] all = new byte[size];
            all[rest - salt.length - 1] = 1;
            System.arraycopy(salt, 0, all, rest - salt.length, salt.length);
            mask(all, rest, hash);
            all[0] &= (byte) (0xFF >> 8 * size - bits);
            System.arraycopy(hash, 0, all, rest, hash.length);
            all[size - 1] = (byte) 0xBC;
            System.arraycopy(all, 0, block, block.length - size, size);
            return Powers.close(privateKey, block);
        } catch (BadPaddingException e) {
            throw new SignatureException("Could not sign data", e);
        } catch (IOException e) {
            throw new SignatureException("Could not encode data", e);
        }
    }

    @Override
    protected boolean engineVerify(byte[] sigBytes) throws SignatureException {
        checkReady();
        try {
            BigInteger modulus = publicKey.getModulus();
            if (sigBytes.length != Powers.size(modulus)) throw new SignatureException("Signature length not correct: got " + sigBytes.length + " but was expecting " + Powers.size(modulus));
            byte[] message = digest();
            byte[] block = Powers.open(publicKey, sigBytes);
            int bits = modulus.bitLength() - 1;
            int size = (bits + 7) / 8;
            if (size < block.length && block[0] != 0) return false;
            byte[] all = Arrays.copyOfRange(block, block.length - size, block.length);
            int rest = size - message.length - 1;
            int salt = rest - params.getSaltLength();
            if (salt < 1 || all[size - 1] != (byte) 0xBC || (all[0] & 0xFF) >> 8 - (8 * size - bits) != 0) return false;
            byte[] hash = Arrays.copyOfRange(all, rest, size - 1);
            mask(all, rest, hash);
            all[0] &= (byte) (0xFF >> 8 * size - bits);
            for (int i = 0; i < salt - 1; i++) if (all[i] != 0) return false;
            return all[salt - 1] == 1 && MessageDigest.isEqual(hash, hash(message, Arrays.copyOfRange(all, salt, rest)));
        } catch (BadPaddingException e) {
            return false;
        } catch (IOException e) {
            throw new SignatureException("Signature encoding error", e);
        } finally {
            reset();
        }
    }

    @Override
    @Deprecated
    protected void engineSetParameter(String param, Object value) {
        throw new UnsupportedOperationException("setParameter() not supported");
    }

    @Override
    protected void engineSetParameter(AlgorithmParameterSpec params) throws InvalidAlgorithmParameterException {
        if (params == null) throw new InvalidAlgorithmParameterException("Parameters cannot be null");
        if (!(params instanceof PSSParameterSpec spec)) throw new InvalidAlgorithmParameterException("parameters must be type PSSParameterSpec");
        RSAPublicKey open = publicKey;
        RSAPrivateKey closed = privateKey;
        if (open != null || closed != null) {
            try {
                checkSize(open != null ? open.getModulus() : closed.getModulus(), spec);
            } catch (ProviderException e) {
                throw new InvalidAlgorithmParameterException(e.getMessage());
            } catch (InvalidKeyException e) {
                throw new InvalidAlgorithmParameterException(e);
            }
        }
        if (!spec.getMGFAlgorithm().equalsIgnoreCase("MGF1")) throw new InvalidAlgorithmParameterException("Only supports MGF1");
        if (spec.getTrailerField() != PSSParameterSpec.TRAILER_FIELD_BC) throw new InvalidAlgorithmParameterException("Only supports TrailerFieldBC(1)");
        // As in Java, the parameters stay when what follows fails, and the digest is still the old one then.
        this.params = spec;
        if (isBusy) throw new ProviderException("Cannot set parameters during operations");
        String name = spec.getDigestAlgorithm();
        try {
            digest = MessageDigest.getInstance(name);
        } catch (NoSuchAlgorithmException e) {
            throw new InvalidAlgorithmParameterException("Unsupported digest algorithm " + name, e);
        }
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
            AlgorithmParameters made = AlgorithmParameters.getInstance("RSASSA-PSS");
            made.init(params);
            return made;
        } catch (NoSuchAlgorithmException | InvalidParameterSpecException e) {
            throw new ProviderException(e.getMessage());
        }
    }
}
