package com.sun.crypto.provider;

import java.io.ByteArrayOutputStream;
import java.security.AlgorithmParameters;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.ProviderException;
import java.security.SecureRandom;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.InvalidParameterSpecException;
import java.util.Arrays;
import javax.crypto.AEADBadTagException;
import javax.crypto.ShortBufferException;
import javax.crypto.spec.GCMParameterSpec;

/** AES with a counter and a check of the text and of more bytes (NIST SP 800-38D). */
public final class GaloisWork extends CipherWork {
    private static final int BLOCK = 16;

    private boolean encrypt;
    private byte[] key;
    private byte[] first;
    /** In bytes. */
    private int tagSize;
    /** Those of the last encryption, which must not use both again. */
    private byte[] lastKey;
    private byte[] lastFirst;
    private boolean isUsed;

    private byte[] hashKey;
    private byte[] start;
    private byte[] counter;
    private byte[] hash;
    /** Until the text begins. */
    private ByteArrayOutputStream more = new ByteArrayOutputStream();
    private boolean hasText;
    private long moreSize;
    private long textSize;
    /** Less than a block to encrypt, or all that there is to decrypt, as nobody may see it before the check. */
    private ByteArrayOutputStream waiting = new ByteArrayOutputStream();

    public GaloisWork(int keySize) {
        super(keySize);
    }

    @Override
    public void init(boolean encrypt, Key key, SecureRandom random) throws InvalidKeyException {
        if (!encrypt) throw new InvalidKeyException("No GCMParameterSpec specified");
        try {
            init(true, key, (AlgorithmParameterSpec) null, random);
        } catch (InvalidAlgorithmParameterException e) {
            throw new InvalidKeyException(e.getMessage());
        }
    }

    @Override
    public void init(boolean encrypt, Key key, AlgorithmParameters parameters, SecureRandom random) throws InvalidKeyException, InvalidAlgorithmParameterException {
        AlgorithmParameterSpec spec = null;
        if (parameters != null) {
            try {
                spec = parameters.getParameterSpec(GCMParameterSpec.class);
            } catch (InvalidParameterSpecException e) {
                throw new InvalidAlgorithmParameterException(e);
            }
        }
        init(encrypt, key, spec, random);
    }

    @Override
    public void init(boolean encrypt, Key key, AlgorithmParameterSpec spec, SecureRandom random) throws InvalidKeyException, InvalidAlgorithmParameterException {
        // Java keeps the first bytes and the size of the tag even if something is wrong.
        if (spec == null) {
            first = random(12, random);
            tagSize = BLOCK;
        } else {
            if (!(spec instanceof GCMParameterSpec gcm)) throw new InvalidAlgorithmParameterException("AlgorithmParameterSpec not of GCMParameterSpec");
            first = gcm.getIV();
            if (first.length == 0) throw new InvalidAlgorithmParameterException("IV is empty");
            int bits = gcm.getTLen();
            if (bits < 96 || bits > 128 || bits % 8 != 0) throw new InvalidAlgorithmParameterException("Unsupported TLen value.  Must be one of {128, 120, 112, 104, 96}");
            tagSize = bits / 8;
        }
        checkSize(key);
        if (key == null) throw new InvalidKeyException("The key must not be null");
        byte[] bytes = key.getEncoded();
        if (bytes == null) throw new InvalidKeyException("Key encoding must not be null");
        // A key that is refused below counts as used, too.
        if (encrypt) {
            if (lastKey != null && MessageDigest.isEqual(bytes, lastKey) && MessageDigest.isEqual(first, lastFirst)) throw new InvalidAlgorithmParameterException("Cannot reuse iv for GCM encryption");
            lastKey = bytes;
            lastFirst = first;
        }
        checkAlgorithm(key);
        checkLength(bytes);
        this.encrypt = encrypt;
        this.key = bytes;
        isUsed = false;
        hashKey = new byte[BLOCK];
        check(CommonCrypto.blocks(CommonCrypto.AES, true, bytes, null, new byte[BLOCK], 0, BLOCK, hashKey));
        start = new byte[BLOCK];
        if (first.length == 12) {
            System.arraycopy(first, 0, start, 0, 12);
            start[15] = 1;
        } else {
            CommonCrypto.hash(hashKey, start, first, 0, first.length);
            CommonCrypto.hash(hashKey, start, sizes(0, first.length), 0, BLOCK);
        }
        begin();
    }

    private void begin() {
        counter = start.clone();
        add(counter, 4, 1);
        hash = new byte[BLOCK];
        more.reset();
        waiting.reset();
        hasText = false;
        moreSize = 0;
        textSize = 0;
    }

    /** Two numbers of bytes, as numbers of bits. */
    private static byte[] sizes(long one, long two) {
        byte[] block = new byte[BLOCK];
        for (int i = 0; i < 8; i++) {
            block[7 - i] = (byte) (8 * one >> 8 * i);
            block[15 - i] = (byte) (8 * two >> 8 * i);
        }
        return block;
    }

    @Override
    public byte[] first() {
        return first == null ? null : first.clone();
    }

    @Override
    public AlgorithmParameters parameters() {
        try {
            AlgorithmParameters parameters = AlgorithmParameters.getInstance("GCM");
            parameters.init(first == null ? new GCMParameterSpec(8 * BLOCK, random(12, null)) : new GCMParameterSpec(8 * tagSize, first));
            return parameters;
        } catch (NoSuchAlgorithmException | InvalidParameterSpecException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public int outputSize(int count) {
        int total = waiting.size() + count;
        return encrypt ? total + tagSize : Math.max(0, total - tagSize);
    }

    @Override
    public byte[] updateBuffer(byte[] bytes, int room) throws ShortBufferException {
        int ready = encrypt ? (waiting.size() + bytes.length) / BLOCK * BLOCK : 0;
        if (room < ready) throw new ShortBufferException("Output buffer must be at least " + ready + " bytes long");
        return update(bytes, 0, bytes.length, room);
    }

    @Override
    public byte[] endBuffer(byte[] bytes, int room) throws ShortBufferException, AEADBadTagException {
        checkUse();
        if (!encrypt) return decrypt(bytes, 0, bytes.length, room, true);
        int size = outputSize(bytes.length);
        if (room < size) throw new ShortBufferException("Output buffer too small, mustbe at least " + size + " bytes long");
        return end(bytes, 0, bytes.length, room);
    }

    private void checkUse() {
        if (encrypt && isUsed) throw new IllegalStateException("Must use either different key or  iv for GCM encryption");
    }

    @Override
    public void more(byte[] bytes, int at, int count) {
        checkUse();
        if (hasText) throw new IllegalStateException("Update has been called; no more AAD data");
        more.write(bytes, at, count);
    }

    private void beginText() {
        if (hasText) return;
        hasText = true;
        moreSize = more.size();
        CommonCrypto.hash(hashKey, hash, more.toByteArray(), 0, more.size());
    }

    @Override
    public byte[] update(byte[] bytes, int at, int count, int room) throws ShortBufferException {
        int total = Math.addExact(waiting.size(), count);
        int ready = encrypt ? total - total % BLOCK : 0;
        if (room < ready) throw new ShortBufferException("Output buffer too small, must be at least " + ready + " bytes long");
        checkUse();
        beginText();
        if (ready == 0) {
            waiting.write(bytes, at, count);
            return new byte[0];
        }
        byte[] all = join(waiting.toByteArray(), waiting.size(), bytes, at, count);
        byte[] result = new byte[ready];
        count(all, 0, ready, result);
        addText(result, 0, ready);
        waiting.reset();
        waiting.write(all, ready, total - ready);
        return result;
    }

    private void addText(byte[] bytes, int at, int count) {
        CommonCrypto.hash(hashKey, hash, bytes, at, count);
        textSize += count;
    }

    /** Only the last four bytes of the block count here. All but the last call are for whole blocks. */
    private void count(byte[] bytes, int at, int size, byte[] result) {
        for (int done = 0; done < size;) {
            long blocks = 0x1_0000_0000L - ((counter[12] & 0xFFL) << 24 | (counter[13] & 0xFF) << 16 | (counter[14] & 0xFF) << 8 | counter[15] & 0xFF);
            int part = (int) Math.min(size - done, blocks * BLOCK);
            check(CommonCrypto.count(key, counter, 0, bytes, at + done, part, result, done));
            add(counter, 4, (part + BLOCK - 1) / BLOCK);
            done += part;
        }
    }

    private byte[] tag() {
        CommonCrypto.hash(hashKey, hash, sizes(moreSize, textSize), 0, BLOCK);
        byte[] tag = new byte[BLOCK];
        check(CommonCrypto.count(key, start, 0, hash, 0, BLOCK, tag, 0));
        return Arrays.copyOf(tag, tagSize);
    }

    @Override
    public byte[] end(byte[] bytes, int at, int count, int room) throws ShortBufferException, AEADBadTagException {
        checkUse();
        if (!encrypt) return decrypt(bytes, at, count, room, false);
        int total = Math.addExact(waiting.size(), count);
        if (room < total + tagSize) throw new ShortBufferException("Output buffer invalid");
        beginText();
        byte[] all = join(waiting.toByteArray(), waiting.size(), bytes, at, count);
        byte[] result = new byte[total + tagSize];
        count(all, 0, total, result);
        addText(result, 0, total);
        System.arraycopy(tag(), 0, result, total, tagSize);
        isUsed = true;
        begin();
        return result;
    }

    private byte[] decrypt(byte[] bytes, int at, int count, int room, boolean isBuffer) throws ShortBufferException, AEADBadTagException {
        int total = Math.addExact(waiting.size(), count);
        int size = total - tagSize;
        // Java forgets the text after an error only if it makes the array for the result.
        boolean isWhole = !isBuffer && room == Integer.MAX_VALUE;
        if (isBuffer && size < 0) throw new AEADBadTagException("Input data too short to contain an expected tag length of " + tagSize + "bytes");
        if (!isBuffer && (size < 0 || room < size)) {
            ShortBufferException wrong = new ShortBufferException("Output buffer invalid");
            if (!isWhole) throw wrong;
            begin();
            throw new ProviderException(wrong);
        }
        beginText();
        byte[] before = hash.clone();
        byte[] all = join(waiting.toByteArray(), waiting.size(), bytes, at, count);
        addText(all, 0, size);
        boolean isRight = MessageDigest.isEqual(tag(), Arrays.copyOfRange(all, size, total));
        if (isRight && room >= size) {
            byte[] result = new byte[size];
            count(all, 0, size, result);
            begin();
            return result;
        }
        hash = before;
        textSize = 0;
        if (isWhole) begin();
        if (isRight) throw new ShortBufferException("Output buffer too small, must be at least " + size + " bytes long");
        throw new AEADBadTagException("Tag mismatch!");
    }
}
