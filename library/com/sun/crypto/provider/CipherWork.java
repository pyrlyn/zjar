package com.sun.crypto.provider;

import java.security.AlgorithmParameters;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.ProviderException;
import java.security.SecureRandom;
import java.security.spec.AlgorithmParameterSpec;
import java.util.Arrays;
import javax.crypto.BadPaddingException;
import javax.crypto.IllegalBlockSizeException;
import javax.crypto.ShortBufferException;

/** What a {@code Cipher} does. The room is how many bytes the caller can take. */
public abstract class CipherWork {
    /** How many bytes a key has to have, or 0. */
    private final int size;

    CipherWork(int size) {
        this.size = size;
    }

    /** The random source is the caller's, or null. */
    public abstract void init(boolean encrypt, Key key, AlgorithmParameterSpec spec, SecureRandom random) throws InvalidKeyException, InvalidAlgorithmParameterException;

    /** Without parameters. */
    public abstract void init(boolean encrypt, Key key, SecureRandom random) throws InvalidKeyException;

    public abstract void init(boolean encrypt, Key key, AlgorithmParameters parameters, SecureRandom random) throws InvalidKeyException, InvalidAlgorithmParameterException;

    public int blockSize() {
        return 16;
    }

    public abstract byte[] first();

    public abstract AlgorithmParameters parameters();

    public abstract int outputSize(int count);

    public abstract byte[] update(byte[] bytes, int at, int count, int room) throws ShortBufferException;

    public abstract byte[] end(byte[] bytes, int at, int count, int room) throws ShortBufferException, IllegalBlockSizeException, BadPaddingException;

    public void more(byte[] bytes, int at, int count) {
        throw new UnsupportedOperationException("The underlying Cipher implementation does not support this method");
    }

    /** All of it, with as much room as it needs. */
    public final byte[] end(byte[] bytes) throws IllegalBlockSizeException, BadPaddingException {
        try {
            return end(bytes, 0, bytes.length, Integer.MAX_VALUE);
        } catch (ShortBufferException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The encoding of a key, encrypted. */
    public byte[] wrap(byte[] encoded) throws InvalidKeyException, IllegalBlockSizeException, BadPaddingException {
        if (encoded == null || encoded.length == 0) throw new InvalidKeyException("Cannot get an encoding of the key to be wrapped");
        return end(encoded);
    }

    /** The encoding of a key of that algorithm. */
    public byte[] unwrap(byte[] wrapped, String algorithm) throws InvalidKeyException {
        try {
            return end(wrapped);
        } catch (BadPaddingException e) {
            throw new InvalidKeyException("The wrapped key is not padded correctly");
        } catch (IllegalBlockSizeException e) {
            throw new InvalidKeyException("The wrapped key does not have the correct length");
        }
    }

    /** For byte buffers, which need more room in Java than arrays. */
    public byte[] updateBuffer(byte[] bytes, int room) throws ShortBufferException {
        if (bytes.length == 0) return bytes;
        checkRoom(bytes.length, room);
        return update(bytes, 0, bytes.length, room);
    }

    public byte[] endBuffer(byte[] bytes, int room) throws ShortBufferException, IllegalBlockSizeException, BadPaddingException {
        checkRoom(bytes.length, room);
        return end(bytes, 0, bytes.length, room);
    }

    private void checkRoom(int count, int room) throws ShortBufferException {
        if (room < outputSize(count)) throw new ShortBufferException("Need at least " + outputSize(count) + " bytes of space in output buffer");
    }

    /** Of an algorithm that has the size of the key in its name. */
    void checkSize(Key key) throws InvalidKeyException {
        if (size == 0) return;
        if (key == null) throw new InvalidKeyException("The key must not be null");
        byte[] bytes = key.getEncoded();
        if (bytes == null) throw new InvalidKeyException("Key encoding must not be null");
        Arrays.fill(bytes, (byte) 0);
        if (bytes.length != size) throw new InvalidKeyException("The key must be " + size + " bytes");
    }

    static void checkAlgorithm(Key key) throws InvalidKeyException {
        String algorithm = key.getAlgorithm();
        if (!algorithm.equalsIgnoreCase("AES") && !algorithm.equalsIgnoreCase("Rijndael")) throw new InvalidKeyException("Wrong algorithm: AES or Rijndael required");
    }

    static void checkLength(byte[] bytes) throws InvalidKeyException {
        if (bytes.length != 16 && bytes.length != 24 && bytes.length != 32) throw new InvalidKeyException("Invalid AES key length: " + bytes.length + " bytes");
    }

    static byte[] random(int size, SecureRandom random) {
        byte[] bytes = new byte[size];
        (random == null ? new SecureRandom() : random).nextBytes(bytes);
        return bytes;
    }

    /** The bytes that wait and these. */
    static byte[] join(byte[] waiting, int size, byte[] bytes, int at, int count) {
        byte[] all = Arrays.copyOf(waiting, size + count);
        System.arraycopy(bytes, at, all, size, count);
        return all;
    }

    static void check(int result) {
        if (result != 0) throw new ProviderException("macOS cannot encrypt or decrypt: " + result);
    }

    /** Adds to a counter in the last bytes of a block. */
    static void add(byte[] counter, int size, int count) {
        long carry = count;
        for (int i = 15; i > 15 - size && carry != 0; i--) {
            carry += counter[i] & 0xFF;
            counter[i] = (byte) carry;
            carry >>= 8;
        }
    }
}
