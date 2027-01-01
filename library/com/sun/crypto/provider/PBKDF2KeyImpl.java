package com.sun.crypto.provider;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Arrays;
import javax.crypto.SecretKey;
import javax.crypto.interfaces.PBEKey;
import javax.crypto.spec.PBEKeySpec;

/** A key from a password (RFC 8018). */
final class PBKDF2KeyImpl implements PBEKey {
    private static final long serialVersionUID = -2234868909660948157L;

    private final char[] password;
    private final byte[] salt;
    private final int rounds;
    private final String algorithm;
    private final byte[] key;

    PBKDF2KeyImpl(PBEKeySpec spec, String algorithm, int digest) {
        password = spec.getPassword();
        salt = spec.getSalt();
        rounds = spec.getIterationCount();
        this.algorithm = algorithm;
        key = new byte[spec.getKeyLength() / 8];
        if (key.length == 0) return;
        byte[] bytes = new String(password).getBytes(StandardCharsets.UTF_8);
        int result = CommonCrypto.derive(digest, bytes, salt, rounds, key);
        Arrays.fill(bytes, (byte) 0);
        CipherWork.check(result);
    }

    @Override
    public String getAlgorithm() {
        return algorithm;
    }

    @Override
    public String getFormat() {
        return "RAW";
    }

    @Override
    public byte[] getEncoded() {
        return key.clone();
    }

    @Override
    public char[] getPassword() {
        return password.clone();
    }

    @Override
    public byte[] getSalt() {
        return salt.clone();
    }

    @Override
    public int getIterationCount() {
        return rounds;
    }

    @Override
    public int hashCode() {
        int hash = 0;
        for (int i = 1; i < key.length; i++) hash += key[i] * i;
        return hash ^ algorithm.toLowerCase(Locale.ENGLISH).hashCode();
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        return obj instanceof SecretKey other && algorithm.equalsIgnoreCase(other.getAlgorithm()) && "RAW".equals(other.getFormat()) && MessageDigest.isEqual(key, other.getEncoded());
    }
}
