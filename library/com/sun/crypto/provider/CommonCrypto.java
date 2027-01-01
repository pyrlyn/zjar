package com.sun.crypto.provider;

/** The ciphers of macOS. These are in src/tls.c. The kinds are the numbers of CommonCrypto. */
public final class CommonCrypto {
    public static final int AES = 0;
    public static final int TRIPLE_DES = 2;
    public static final int RC2 = 5;

    private CommonCrypto() {
    }

    /** A key from a password (PBKDF2). Returns 0 or an error. */
    public static native int derive(int kind, byte[] password, byte[] salt, int rounds, byte[] key);

    public static native void mac(int kind, byte[] key, byte[] bytes, byte[] mac);

    /** Encrypts or decrypts whole blocks, which are chained if there is something before the first one. Returns 0 or an error. */
    public static native int blocks(int kind, boolean encrypt, byte[] key, byte[] first, byte[] bytes, int at, int count, byte[] result);

    /** Encrypts or decrypts with AES and a counter, of whose first block some bytes are used already. */
    static native int count(byte[] key, byte[] counter, int used, byte[] bytes, int at, int count, byte[] result, int to);

    /** Adds bytes to the hash of GCM, with zeros up to a whole block. */
    static native void hash(byte[] key, byte[] hash, byte[] bytes, int at, int count);
}
