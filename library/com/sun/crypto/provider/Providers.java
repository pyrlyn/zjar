package com.sun.crypto.provider;

import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.util.List;
import java.util.Locale;

/** The names of Java's providers. The algorithms are those of SunJCE, and those for keys and signatures of two others. */
public final class Providers {
    private static final List<String> OTHERS = List.of("SUN", "SunRsaSign", "SunEC", "SunJSSE", "SunJGSS", "SunSASL", "XMLDSig", "SunPCSC", "JdkLDAP", "JdkSASL", "Apple", "SunPKCS11");

    private static final List<String> OTHER_KEYS = List.of("DSA", "1.2.840.10040.4.1", "1.3.14.3.2.12", "DH", "DIFFIEHELLMAN", "1.2.840.113549.1.3.1",
        "EDDSA", "ED25519", "ED448", "1.3.101.112", "1.3.101.113", "XDH", "X25519", "X448", "1.3.101.110", "1.3.101.111", "RSASSA-PSS", "PSS", "1.2.840.113549.1.1.10",
        "ML-DSA", "ML-DSA-44", "ML-DSA-65", "ML-DSA-87", "2.16.840.1.101.3.4.3.17", "2.16.840.1.101.3.4.3.18", "2.16.840.1.101.3.4.3.19",
        "ML-KEM", "ML-KEM-512", "ML-KEM-768", "ML-KEM-1024", "2.16.840.1.101.3.4.4.1", "2.16.840.1.101.3.4.4.2", "2.16.840.1.101.3.4.4.3");

    private Providers() {
    }

    /** Whether it is the one with the algorithms of this package. */
    public static boolean isOurs(String provider, boolean isCipher) throws NoSuchProviderException {
        if (provider == null || provider.isEmpty()) throw new IllegalArgumentException(isCipher ? "Missing provider" : "missing provider");
        if (provider.equals("SunJCE")) return true;
        if (!OTHERS.contains(provider)) throw new NoSuchProviderException((isCipher ? "No such provider: " : "no such provider: ") + provider);
        return false;
    }

    /** Refuses a provider other than that which has the algorithm, or any if that is null. */
    public static void check(String algorithm, String provider, String its) throws NoSuchAlgorithmException, NoSuchProviderException {
        isOurs(provider, false);
        if (!provider.equals(its)) throw new NoSuchAlgorithmException("no such algorithm: " + algorithm + " for provider " + provider);
    }

    /** Refuses a provider that does not have the algorithm. */
    public static void check(String algorithm, String provider, boolean isKnown) throws NoSuchAlgorithmException, NoSuchProviderException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        if (!isOurs(provider, false) || !isKnown) throw new NoSuchAlgorithmException("no such algorithm: " + algorithm + " for provider " + provider);
    }

    /** Whether the name in capital letters is that of an algorithm with a password, which are not here. */
    public static boolean isPassword(String name) {
        if (name.startsWith("OID.")) name = name.substring(4);
        return name.startsWith("PBE") || name.startsWith("1.2.840.113549.1.12.1.") || name.equals("1.2.840.113549.1.5.3");
    }

    /** Whether Java has a `KeyFactory` and a `KeyPairGenerator` of that name, but for RSA and EC, and zjar has not. */
    public static boolean isOtherKey(String algorithm) {
        String name = algorithm.toUpperCase(Locale.ENGLISH);
        return OTHER_KEYS.contains(name.startsWith("OID.") && !name.equals("OID.1.3.14.3.2.12") ? name.substring(4) : name) && !name.matches("OID\\.[A-Z].*");
    }

    /** The digest of an HMAC, "SHA-256" for "HmacSHA256", or null. */
    public static String digest(String name) {
        return switch (name.toUpperCase(Locale.ENGLISH)) {
            case "HMACMD5" -> "MD5";
            case "HMACSHA1", "1.2.840.113549.2.7", "OID.1.2.840.113549.2.7" -> "SHA-1";
            case "HMACSHA224", "1.2.840.113549.2.8", "OID.1.2.840.113549.2.8" -> "SHA-224";
            case "HMACSHA256", "1.2.840.113549.2.9", "OID.1.2.840.113549.2.9" -> "SHA-256";
            case "HMACSHA384", "1.2.840.113549.2.10", "OID.1.2.840.113549.2.10" -> "SHA-384";
            case "HMACSHA512", "1.2.840.113549.2.11", "OID.1.2.840.113549.2.11" -> "SHA-512";
            case "HMACSHA512/224", "1.2.840.113549.2.12", "OID.1.2.840.113549.2.12" -> "SHA-512/224";
            case "HMACSHA512/256", "1.2.840.113549.2.13", "OID.1.2.840.113549.2.13" -> "SHA-512/256";
            case "HMACSHA3-224", "2.16.840.1.101.3.4.2.13", "OID.2.16.840.1.101.3.4.2.13" -> "SHA3-224";
            case "HMACSHA3-256", "2.16.840.1.101.3.4.2.14", "OID.2.16.840.1.101.3.4.2.14" -> "SHA3-256";
            case "HMACSHA3-384", "2.16.840.1.101.3.4.2.15", "OID.2.16.840.1.101.3.4.2.15" -> "SHA3-384";
            case "HMACSHA3-512", "2.16.840.1.101.3.4.2.16", "OID.2.16.840.1.101.3.4.2.16" -> "SHA3-512";
            default -> null;
        };
    }
}
