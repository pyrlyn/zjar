package com.sun.crypto.provider;

import javax.crypto.SecretKey;
import javax.crypto.interfaces.PBEKey;
import javax.crypto.spec.PBEKeySpec;

/** What a {@code SecretKeyFactory} does with keys from passwords. */
public final class PasswordWork {
    private PasswordWork() {
    }

    /** The digest is a number of CommonCrypto. */
    public static PBEKey key(PBEKeySpec spec, String algorithm, int digest) {
        return new PBKDF2KeyImpl(spec, algorithm, digest);
    }

    /** Whether the method above made it. */
    public static boolean isOwn(SecretKey key) {
        return key instanceof PBKDF2KeyImpl;
    }
}
