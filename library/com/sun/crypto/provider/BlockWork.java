package com.sun.crypto.provider;

import java.security.AlgorithmParameters;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.InvalidParameterSpecException;
import java.util.Arrays;
import javax.crypto.BadPaddingException;
import javax.crypto.IllegalBlockSizeException;
import javax.crypto.ShortBufferException;
import javax.crypto.spec.IvParameterSpec;

/** AES block after block: each on its own, chained, or with a counter. */
public final class BlockWork extends CipherWork {
    public static final int ALONE = 0;
    public static final int CHAINED = 1;
    public static final int COUNTED = 2;

    private static final int BLOCK = 16;

    private final int mode;
    private final boolean isPadded;
    private boolean encrypt;
    private byte[] key;
    /** Null for blocks on their own. */
    private byte[] first;
    /** The last encrypted block, or the counter. */
    private byte[] state;
    /** How many bytes of the counter's block are used. */
    private int used;
    /** Less than a block, or up to two of them when the last one may be padded. */
    private byte[] waiting = new byte[2 * BLOCK];
    private int size;

    public BlockWork(int keySize, int mode, boolean isPadded) {
        super(keySize);
        this.mode = mode;
        this.isPadded = isPadded;
    }

    @Override
    public void init(boolean encrypt, Key key, SecureRandom random) throws InvalidKeyException {
        try {
            init(encrypt, key, (AlgorithmParameterSpec) null, random);
        } catch (InvalidAlgorithmParameterException e) {
            throw new InvalidKeyException(e.getMessage());
        }
    }

    @Override
    public void init(boolean encrypt, Key key, AlgorithmParameters parameters, SecureRandom random) throws InvalidKeyException, InvalidAlgorithmParameterException {
        checkSize(key);
        AlgorithmParameterSpec spec = null;
        if (parameters != null) {
            try {
                spec = parameters.getParameterSpec(IvParameterSpec.class);
            } catch (InvalidParameterSpecException e) {
                throw new InvalidAlgorithmParameterException("Wrong parameter type: IV expected");
            }
        }
        init(encrypt, key, spec, random);
    }

    @Override
    public void init(boolean encrypt, Key key, AlgorithmParameterSpec spec, SecureRandom random) throws InvalidKeyException, InvalidAlgorithmParameterException {
        checkSize(key);
        if (key == null) throw new InvalidKeyException("No key given");
        if (!"RAW".equalsIgnoreCase(key.getFormat())) throw new InvalidKeyException("Wrong format: RAW bytes needed");
        byte[] bytes = key.getEncoded();
        if (bytes == null) throw new InvalidKeyException("RAW key bytes missing");
        byte[] first = null;
        if (spec != null) {
            if (!(spec instanceof IvParameterSpec iv)) throw new InvalidAlgorithmParameterException("Unsupported parameter: " + spec);
            first = iv.getIV();
            if (first.length != BLOCK) throw new InvalidAlgorithmParameterException("Wrong IV length: must be 16 bytes long");
            if (mode == ALONE) throw new InvalidAlgorithmParameterException("ECB mode cannot use IV");
        } else if (mode != ALONE) {
            if (!encrypt) throw new InvalidAlgorithmParameterException("Parameters missing");
            first = random(BLOCK, random);
        }
        // Java keeps it even if the key is wrong.
        this.first = first;
        checkAlgorithm(key);
        checkLength(bytes);
        this.encrypt = encrypt;
        this.key = bytes;
        begin();
    }

    private void begin() {
        state = first == null ? null : first.clone();
        used = 0;
        size = 0;
    }

    @Override
    public byte[] first() {
        return first == null ? null : first.clone();
    }

    @Override
    public AlgorithmParameters parameters() {
        if (mode == ALONE) return null;
        try {
            AlgorithmParameters parameters = AlgorithmParameters.getInstance("AES");
            parameters.init(new IvParameterSpec(first == null ? random(BLOCK, null) : first));
            return parameters;
        } catch (NoSuchAlgorithmException | InvalidParameterSpecException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public int outputSize(int count) {
        int total = Math.addExact(size, count);
        return isPadded && encrypt ? Math.addExact(total, BLOCK - total % BLOCK) : total;
    }

    @Override
    public byte[] update(byte[] bytes, int at, int count, int room) throws ShortBufferException {
        int total = Math.addExact(size, count);
        // The last block may be padded.
        int ready = mode == COUNTED ? total : isPadded && !encrypt ? Math.max(0, total - BLOCK) : total;
        if (mode != COUNTED) ready -= ready % BLOCK;
        if (room < ready) throw new ShortBufferException("Output buffer must be (at least) " + ready + " bytes long");
        if (ready == 0) {
            System.arraycopy(bytes, at, waiting, size, count);
            size = total;
            return new byte[0];
        }
        if (size > 0) {
            bytes = join(waiting, size, bytes, at, count);
            at = 0;
        }
        byte[] result = work(bytes, at, ready);
        if (mode == CHAINED) {
            state = encrypt ? Arrays.copyOfRange(result, ready - BLOCK, ready) : Arrays.copyOfRange(bytes, at + ready - BLOCK, at + ready);
        } else if (mode == COUNTED) {
            add(state, BLOCK, (used + ready) / BLOCK);
            used = (used + ready) % BLOCK;
        }
        size = total - ready;
        System.arraycopy(bytes, at + ready, waiting, 0, size);
        return result;
    }

    private byte[] work(byte[] bytes, int at, int count) {
        byte[] result = new byte[count];
        if (count == 0) return result;
        check(mode == COUNTED ? CommonCrypto.count(key, state, used, bytes, at, count, result, 0) : CommonCrypto.blocks(CommonCrypto.AES, encrypt, key, state, bytes, at, count, result));
        return result;
    }

    @Override
    public byte[] end(byte[] bytes, int at, int count, int room) throws ShortBufferException, IllegalBlockSizeException, BadPaddingException {
        int total = Math.addExact(size, count);
        int fill = isPadded && encrypt ? BLOCK - total % BLOCK : 0;
        int least = encrypt ? total + fill : total - BLOCK;
        if (room < least) throw new ShortBufferException("Output buffer must be (at least) " + least + " bytes long");
        if (mode != COUNTED && (total + fill) % BLOCK != 0) {
            // Java leaves zeros for the bytes that wait.
            if (encrypt) Arrays.fill(waiting, 0, size, (byte) 0);
            throw new IllegalBlockSizeException(isPadded ? "Input length must be multiple of 16 when decrypting with padded cipher" : "Input length not multiple of 16 bytes");
        }
        byte[] all = join(waiting, size, bytes, at, count);
        if (fill > 0) {
            all = Arrays.copyOf(all, total + fill);
            Arrays.fill(all, total, all.length, (byte) fill);
        }
        byte[] result = work(all, 0, all.length);
        if (isPadded && !encrypt && total > 0) {
            int last = result[total - 1];
            boolean isWrong = last < 1 || last > BLOCK;
            for (int i = total - last; !isWrong && i < total; i++) isWrong = result[i] != last;
            // The bytes still wait, but the next ones are chained to these.
            if (isWrong && mode == CHAINED) state = Arrays.copyOfRange(all, total - BLOCK, total);
            if (isWrong) throw new BadPaddingException("Given final block not properly padded. Such issues can arise if a bad key is used during decryption.");
            result = Arrays.copyOf(result, total - last);
        }
        if (room < result.length) throw new ShortBufferException("Output buffer too short: " + room + " bytes given, " + result.length + " bytes needed");
        begin();
        return result;
    }
}
