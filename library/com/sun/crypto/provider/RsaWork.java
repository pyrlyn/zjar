package com.sun.crypto.provider;

import java.math.BigInteger;
import java.security.AlgorithmParameters;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.InvalidParameterSpecException;
import java.security.spec.MGF1ParameterSpec;
import java.util.Arrays;
import javax.crypto.BadPaddingException;
import javax.crypto.IllegalBlockSizeException;
import javax.crypto.ShortBufferException;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import sun.security.rsa.OaepForm;
import sun.security.rsa.Powers;
import sun.security.rsa.RsaKeys;

/** RSA of one block: without padding, with that of PKCS #1, or with OAEP (RFC 8017, 7). */
public final class RsaWork extends CipherWork {
    /** Of PKCS #1: two bytes before the padding, one after it, and at least eight of it. */
    private static final int PADDING = 11;

    /** The digest that the name of the padding says, or null if it is not OAEP. */
    private final String digestName;
    private final boolean isPadded;
    /** Null before the first init. */
    private OAEPParameterSpec oaep;
    private RSAPublicKey open;
    private RSAPrivateKey closed;
    private boolean encrypt;
    private SecureRandom random;
    private MessageDigest mask;
    /** The digest of the label. */
    private byte[] label;
    /** Of the modulus, in bytes. */
    private int size;
    private int limit;
    private byte[] waiting = new byte[0];
    /** More than the limit if there was too much, until the next init. */
    private int count;

    public RsaWork(boolean isPadded, String digestName) {
        super(0);
        this.isPadded = isPadded;
        this.digestName = digestName;
    }

    @Override
    public int blockSize() {
        return 0;
    }

    @Override
    public void init(boolean encrypt, Key key, SecureRandom random) throws InvalidKeyException {
        try {
            init(encrypt, key, (AlgorithmParameterSpec) null, random);
        } catch (InvalidAlgorithmParameterException e) {
            throw new InvalidKeyException("Wrong parameters", e);
        }
    }

    @Override
    public void init(boolean encrypt, Key key, AlgorithmParameters parameters, SecureRandom random) throws InvalidKeyException, InvalidAlgorithmParameterException {
        AlgorithmParameterSpec spec = null;
        if (parameters != null) {
            try {
                spec = parameters.getParameterSpec(OAEPParameterSpec.class);
            } catch (InvalidParameterSpecException e) {
                throw new InvalidAlgorithmParameterException("Wrong parameter", e);
            }
        }
        init(encrypt, key, spec, random);
    }

    @Override
    public void init(boolean encrypt, Key key, AlgorithmParameterSpec spec, SecureRandom random) throws InvalidKeyException, InvalidAlgorithmParameterException {
        Key its = RsaKeys.of(key);
        open = its instanceof RSAPublicKey one ? one : null;
        closed = its instanceof RSAPrivateKey one ? one : null;
        this.encrypt = encrypt;
        this.random = random;
        BigInteger modulus = open != null ? open.getModulus() : closed.getModulus();
        size = Powers.size(modulus);
        Arrays.fill(waiting, (byte) 0);
        waiting = new byte[0];
        count = 0;
        if (digestName != null) {
            limit = begin(spec);
            if (!encrypt) limit = size;
            return;
        }
        if (spec != null) throw new InvalidAlgorithmParameterException("Parameters not supported");
        limit = encrypt && isPadded ? size - PADDING : size;
    }

    /** For OAEP. How many bytes can be encrypted. */
    private int begin(AlgorithmParameterSpec spec) throws InvalidKeyException, InvalidAlgorithmParameterException {
        if (encrypt != (open != null)) throw new InvalidKeyException("OAEP cannot be used to sign or verify signatures");
        if (spec == null) {
            oaep = new OAEPParameterSpec(digestName, "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT);
        } else if (spec instanceof OAEPParameterSpec its) {
            oaep = its;
        } else {
            throw new InvalidAlgorithmParameterException("Wrong Parameters for OAEP Padding");
        }
        if (!oaep.getMGFAlgorithm().equalsIgnoreCase("MGF1")) throw new InvalidAlgorithmParameterException("Unsupported MGF algo: " + oaep.getMGFAlgorithm());
        String maskName = ((MGF1ParameterSpec) oaep.getMGFParameters()).getDigestAlgorithm();
        String source = oaep.getPSource().getAlgorithm();
        if (!source.equalsIgnoreCase("PSpecified")) throw new InvalidAlgorithmParameterException("Unsupported pSource algo: " + source);
        byte[] text = OaepForm.label(oaep);
        try {
            MessageDigest digest = MessageDigest.getInstance(oaep.getDigestAlgorithm());
            mask = MessageDigest.getInstance(maskName);
            label = digest.digest(text);
        } catch (NoSuchAlgorithmException e) {
            throw new InvalidKeyException("Digest not available", e);
        }
        int limit = size - 2 - 2 * label.length;
        if (limit <= 0) throw new InvalidKeyException("Key is too short for encryption using OAEPPadding with " + oaep.getDigestAlgorithm() + " and MGF1" + maskName);
        return limit;
    }

    @Override
    public byte[] first() {
        return null;
    }

    @Override
    public AlgorithmParameters parameters() {
        if (oaep == null) return null;
        try {
            AlgorithmParameters parameters = AlgorithmParameters.getInstance("OAEP");
            parameters.init(oaep);
            return parameters;
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("Cannot find OAEP AlgorithmParameters implementation in SunJCE provider");
        } catch (InvalidParameterSpecException e) {
            throw new RuntimeException("OAEPParameterSpec not supported");
        }
    }

    @Override
    public int outputSize(int count) {
        return size;
    }

    /** Only keeps the bytes. */
    @Override
    public byte[] update(byte[] bytes, int at, int count, int room) {
        if (count <= limit - this.count) {
            waiting = join(waiting, this.count, bytes, at, count);
            this.count += count;
        } else {
            this.count = limit + 1;
        }
        return new byte[0];
    }

    @Override
    public byte[] end(byte[] bytes, int at, int count, int room) throws ShortBufferException, IllegalBlockSizeException, BadPaddingException {
        if (room < size) throw new ShortBufferException("Need " + size + " bytes for output");
        update(bytes, at, count, room);
        if (this.count > limit) throw new IllegalBlockSizeException("Data must not be longer than " + limit + " bytes");
        byte[] data = waiting;
        waiting = new byte[0];
        this.count = 0;
        try {
            if (encrypt) return power(digestName != null ? hide(data) : isPadded ? pad(data) : fill(data));
            byte[] block = power(fill(data));
            return digestName != null ? find(block) : isPadded ? strip(block) : block;
        } finally {
            Arrays.fill(data, (byte) 0);
        }
    }

    private byte[] power(byte[] block) throws BadPaddingException {
        return open != null ? Powers.open(open, block) : Powers.close(closed, block);
    }

    /** With zeros before it. */
    private byte[] fill(byte[] data) {
        byte[] block = new byte[size];
        System.arraycopy(data, 0, block, size - data.length, data.length);
        return block;
    }

    /** With random bytes that are not zero for a public key, and with ones for a private key. */
    private byte[] pad(byte[] data) {
        byte[] block = fill(data);
        int end = size - data.length - 1;
        if (closed != null) {
            block[1] = 1;
            Arrays.fill(block, 2, end, (byte) 0xFF);
            return block;
        }
        block[1] = 2;
        SecureRandom random = this.random == null ? new SecureRandom() : this.random;
        for (int at = 2; at < end;) {
            // Some more, for those that are zero.
            byte[] some = random(end - at + 4, random);
            for (byte one : some) if (one != 0 && at < end) block[at++] = one;
        }
        return block;
    }

    /** What to do does not depend on where the padding is wrong, so that the time does not say it. */
    private byte[] strip(byte[] block) throws BadPaddingException {
        int type = open != null ? 1 : 2;
        int wrong = block[0] | block[1] ^ type;
        int from = 0;
        for (int i = 2; i < size; i++) {
            if (from == 0) {
                if (block[i] == 0) from = i + 1;
                else if (type == 1) wrong |= block[i] ^ -1;
            }
        }
        if (from < PADDING) wrong |= 1;
        if (wrong != 0) throw new BadPaddingException("Padding error in " + (type == 1 ? "verification" : "decryption"));
        return Arrays.copyOfRange(block, from, size);
    }

    /** A zero, the seed and the rest, each under the mask that the other gives. The rest is the digest of the label, zeros, a one and the data. */
    private byte[] hide(byte[] data) {
        byte[] block = fill(data);
        byte[] seed = random(label.length, random);
        int rest = 1 + seed.length;
        System.arraycopy(seed, 0, block, 1, seed.length);
        System.arraycopy(label, 0, block, rest, label.length);
        block[size - data.length - 1] = 1;
        Powers.mask(block, rest, size - rest, mask, seed);
        Powers.mask(block, 1, seed.length, mask, Arrays.copyOfRange(block, rest, size));
        return block;
    }

    /** Looks at the whole block before it says that something is wrong, as {@link #strip}. */
    private byte[] find(byte[] block) throws BadPaddingException {
        int rest = 1 + label.length;
        Powers.mask(block, 1, label.length, mask, Arrays.copyOfRange(block, rest, size));
        Powers.mask(block, rest, size - rest, mask, Arrays.copyOfRange(block, 1, rest));
        int wrong = block[0];
        for (int i = 0; i < label.length; i++) wrong |= block[rest + i] ^ label[i];
        int from = 0;
        for (int i = rest + label.length; i < size; i++) {
            if (from == 0 && block[i] != 0) {
                from = i + 1;
                wrong |= block[i] ^ 1;
            }
        }
        if (wrong != 0 || from == 0) throw new BadPaddingException("Padding error in decryption");
        return Arrays.copyOfRange(block, from, size);
    }

    @Override
    public byte[] wrap(byte[] encoded) throws InvalidKeyException, IllegalBlockSizeException, BadPaddingException {
        if (encoded == null || encoded.length == 0) throw new InvalidKeyException("Could not obtain encoded key");
        if (encoded.length > limit) throw new InvalidKeyException("Key is too long for wrapping");
        return end(encoded);
    }

    @Override
    public byte[] unwrap(byte[] wrapped, String algorithm) throws InvalidKeyException {
        if (wrapped == null) throw new NullPointerException("Cannot read the array length because \"wrappedKey\" is null");
        if (wrapped.length > size) throw new InvalidKeyException("Key is too long for unwrapping");
        if (algorithm == null) throw new NullPointerException("Cannot invoke \"String.equals(Object)\" because \"algorithm\" is null");
        if (algorithm.equals("TlsRsaPremasterSecret")) throw new IllegalStateException("No TlsRsaPremasterSecretParameterSpec specified");
        try {
            return end(wrapped);
        } catch (BadPaddingException | IllegalBlockSizeException e) {
            throw new InvalidKeyException("Unwrapping failed", e);
        }
    }
}
