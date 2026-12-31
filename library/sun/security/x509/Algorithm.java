package sun.security.x509;

import java.io.IOException;
import java.util.Arrays;
import sun.security.rsa.PssForm;
import sun.security.util.Der;
import sun.security.util.NamedCurve;

/** What signs a certificate, or what a key is for. */
public final class Algorithm {
    public static final String RSA = "1.2.840.113549.1.1.1";
    public static final String EC = "1.2.840.10045.2.1";

    /** The identifiers that Java knows, and their names. The first one is that which Java gives. */
    private static final String[] NAMES = {
        "1.2.840.113549.1.1.1 RSA",
        "1.2.840.113549.1.1 RSA",
        "1.2.840.113549.1.1.2 MD2withRSA",
        "1.2.840.113549.1.1.4 MD5withRSA",
        "1.2.840.113549.1.1.5 SHA1withRSA",
        "1.2.840.113549.1.1.7 OAEP",
        "1.2.840.113549.1.1.8 MGF1",
        "1.2.840.113549.1.1.9 PSpecified",
        "1.2.840.113549.1.1.10 RSASSA-PSS PSS",
        "1.2.840.113549.1.1.11 SHA256withRSA",
        "1.2.840.113549.1.1.12 SHA384withRSA",
        "1.2.840.113549.1.1.13 SHA512withRSA",
        "1.2.840.113549.1.1.14 SHA224withRSA",
        "1.2.840.113549.1.1.15 SHA512/224withRSA",
        "1.2.840.113549.1.1.16 SHA512/256withRSA",
        "1.2.840.113549.1.3.1 DiffieHellman DH",
        "1.2.840.113549.1.5.3 PBEWithMD5AndDES",
        "1.2.840.113549.1.5.12 PBKDF2WithHmacSHA1",
        "1.2.840.113549.1.5.13 PBES2",
        "1.2.840.113549.1.7 PKCS7",
        "1.2.840.113549.1.7.1 Data",
        "1.2.840.113549.1.7.2 SignedData",
        "1.2.840.113549.1.9.1 EmailAddress",
        "1.2.840.113549.1.9.16.3.18 ChaCha20-Poly1305",
        "1.2.840.113549.1.12.1.1 PBEWithSHA1AndRC4_128",
        "1.2.840.113549.1.12.1.2 PBEWithSHA1AndRC4_40",
        "1.2.840.113549.1.12.1.3 PBEWithSHA1AndDESede",
        "1.2.840.113549.1.12.1.5 PBEWithSHA1AndRC2_128",
        "1.2.840.113549.1.12.1.6 PBEWithSHA1AndRC2_40",
        "1.2.840.113549.2.2 MD2",
        "1.2.840.113549.2.5 MD5",
        "1.2.840.113549.2.7 HmacSHA1",
        "1.2.840.113549.2.8 HmacSHA224",
        "1.2.840.113549.2.9 HmacSHA256",
        "1.2.840.113549.2.10 HmacSHA384",
        "1.2.840.113549.2.11 HmacSHA512",
        "1.2.840.113549.2.12 HmacSHA512/224",
        "1.2.840.113549.2.13 HmacSHA512/256",
        "1.2.840.113549.3.4 ARCFOUR RC4",
        "1.2.840.10045.2.1 EC",
        "1.2.840.10045.3.1.7 secp256r1",
        "1.2.840.10045.4.1 SHA1withECDSA",
        "1.2.840.10045.4.3 SpecifiedSHA2withECDSA",
        "1.2.840.10045.4.3.1 SHA224withECDSA",
        "1.2.840.10045.4.3.2 SHA256withECDSA",
        "1.2.840.10045.4.3.3 SHA384withECDSA",
        "1.2.840.10045.4.3.4 SHA512withECDSA",
        "1.2.840.10040.4.1 DSA",
        "1.2.840.10040.4.3 SHA1withDSA DSS",
        "1.3.14.3.2.7 DES/CBC DES",
        "1.3.14.3.2.17 DESede",
        "1.3.14.3.2.26 SHA-1 SHA SHA1",
        "1.3.101.110 X25519",
        "1.3.101.111 X448",
        "1.3.101.112 Ed25519",
        "1.3.101.113 Ed448",
        "1.3.132.1.12 ECDH",
        "2.5.29.15 KeyUsage",
        "2.16.840.1.101.3.4.1 AES",
        "2.16.840.1.101.3.4.1.1 AES_128/ECB/NoPadding",
        "2.16.840.1.101.3.4.1.2 AES_128/CBC/NoPadding",
        "2.16.840.1.101.3.4.1.3 AES_128/OFB/NoPadding",
        "2.16.840.1.101.3.4.1.4 AES_128/CFB/NoPadding",
        "2.16.840.1.101.3.4.1.5 AES_128/KW/NoPadding AESWrap_128",
        "2.16.840.1.101.3.4.1.6 AES_128/GCM/NoPadding",
        "2.16.840.1.101.3.4.1.8 AES_128/KWP/NoPadding AESWrapPad_128",
        "2.16.840.1.101.3.4.1.21 AES_192/ECB/NoPadding",
        "2.16.840.1.101.3.4.1.22 AES_192/CBC/NoPadding",
        "2.16.840.1.101.3.4.1.23 AES_192/OFB/NoPadding",
        "2.16.840.1.101.3.4.1.24 AES_192/CFB/NoPadding",
        "2.16.840.1.101.3.4.1.25 AES_192/KW/NoPadding AESWrap_192",
        "2.16.840.1.101.3.4.1.26 AES_192/GCM/NoPadding",
        "2.16.840.1.101.3.4.1.28 AES_192/KWP/NoPadding AESWrapPad_192",
        "2.16.840.1.101.3.4.1.41 AES_256/ECB/NoPadding",
        "2.16.840.1.101.3.4.1.42 AES_256/CBC/NoPadding",
        "2.16.840.1.101.3.4.1.43 AES_256/OFB/NoPadding",
        "2.16.840.1.101.3.4.1.44 AES_256/CFB/NoPadding",
        "2.16.840.1.101.3.4.1.45 AES_256/KW/NoPadding AESWrap_256",
        "2.16.840.1.101.3.4.1.46 AES_256/GCM/NoPadding",
        "2.16.840.1.101.3.4.1.48 AES_256/KWP/NoPadding AESWrapPad_256",
        "2.16.840.1.101.3.4.2.1 SHA-256 SHA256",
        "2.16.840.1.101.3.4.2.2 SHA-384 SHA384",
        "2.16.840.1.101.3.4.2.3 SHA-512 SHA512",
        "2.16.840.1.101.3.4.2.4 SHA-224 SHA224",
        "2.16.840.1.101.3.4.2.5 SHA-512/224 SHA512/224",
        "2.16.840.1.101.3.4.2.6 SHA-512/256 SHA512/256",
        "2.16.840.1.101.3.4.2.7 SHA3-224",
        "2.16.840.1.101.3.4.2.8 SHA3-256",
        "2.16.840.1.101.3.4.2.9 SHA3-384",
        "2.16.840.1.101.3.4.2.10 SHA3-512",
        "2.16.840.1.101.3.4.2.11 SHAKE128 SHAKE128-256",
        "2.16.840.1.101.3.4.2.12 SHAKE256 SHAKE256-512",
        "2.16.840.1.101.3.4.2.13 HmacSHA3-224",
        "2.16.840.1.101.3.4.2.14 HmacSHA3-256",
        "2.16.840.1.101.3.4.2.15 HmacSHA3-384",
        "2.16.840.1.101.3.4.2.16 HmacSHA3-512",
        "2.16.840.1.101.3.4.2.17 SHAKE128-LEN",
        "2.16.840.1.101.3.4.2.18 SHAKE256-LEN",
        "2.16.840.1.101.3.4.3.1 SHA224withDSA",
        "2.16.840.1.101.3.4.3.2 SHA256withDSA",
        "2.16.840.1.101.3.4.3.3 SHA384withDSA",
        "2.16.840.1.101.3.4.3.4 SHA512withDSA",
        "2.16.840.1.101.3.4.3.5 SHA3-224withDSA",
        "2.16.840.1.101.3.4.3.6 SHA3-256withDSA",
        "2.16.840.1.101.3.4.3.7 SHA3-384withDSA",
        "2.16.840.1.101.3.4.3.8 SHA3-512withDSA",
        "2.16.840.1.101.3.4.3.9 SHA3-224withECDSA",
        "2.16.840.1.101.3.4.3.10 SHA3-256withECDSA",
        "2.16.840.1.101.3.4.3.11 SHA3-384withECDSA",
        "2.16.840.1.101.3.4.3.12 SHA3-512withECDSA",
        "2.16.840.1.101.3.4.3.13 SHA3-224withRSA",
        "2.16.840.1.101.3.4.3.14 SHA3-256withRSA",
        "2.16.840.1.101.3.4.3.15 SHA3-384withRSA",
        "2.16.840.1.101.3.4.3.16 SHA3-512withRSA",
        "2.16.840.1.101.3.4.3.17 ML-DSA-44",
        "2.16.840.1.101.3.4.3.18 ML-DSA-65",
        "2.16.840.1.101.3.4.3.19 ML-DSA-87",
        "2.16.840.1.101.3.4.4.1 ML-KEM-512",
        "2.16.840.1.101.3.4.4.2 ML-KEM-768",
        "2.16.840.1.101.3.4.4.3 ML-KEM-1024",
        "1.3.14.3.2.12 DSA",
        "1.3.14.3.2.13 SHA1withDSA",
        "1.3.14.3.2.15 SHA1withRSA",
        "1.3.14.3.2.27 SHA1withDSA",
        "1.3.14.3.2.29 SHA1withRSA",
    };

    public final String id;
    /** Null if there are none, or if they are NULL. */
    public final byte[] parameters;
    private final boolean hasNull;

    private Algorithm(String id, byte[] parameters, boolean hasNull) {
        this.id = id;
        this.parameters = parameters;
        this.hasNull = hasNull;
    }

    public static Algorithm of(Der algorithm) throws IOException {
        if (algorithm.tag != Der.SEQUENCE) throw new IOException("algid parse error, not a sequence");
        Der in = new Der(algorithm.encoded());
        String id = in.next().object();
        if (!in.hasMore()) return new Algorithm(id, null, false);
        Der parameters = in.next();
        if (parameters.tag == Der.NULL) {
            if (parameters.length() != 0) throw new IOException("invalid NULL");
            if (in.hasMore()) throw new IOException("Invalid AlgorithmIdentifier: extra data");
            return new Algorithm(id, null, true);
        }
        if (in.hasMore()) throw new IOException("Invalid AlgorithmIdentifier: extra data");
        if (id.equals("1.2.840.113549.1.1.10")) {
            if (parameters.tag != Der.SEQUENCE) throw new IOException("Invalid encoded PSSParameters");
            PssForm.decode(new Der(parameters.encoded()));
        }
        return new Algorithm(id, parameters.encoded(), false);
    }

    /** Looks into the parameters of an algorithm of a key, with the errors of Java. */
    public void checkForKey() throws IOException {
        if (parameters == null) return;
        Der in = new Der(parameters);
        if (id.equals(EC)) NamedCurve.ofKey(in);
        else if (id.equals("1.2.840.10046.2.1") && in.tag != Der.SEQUENCE) throw new IOException("DH params parsing error");
    }

    /** Java gives a key of RSA the NULL that it should have. */
    public byte[] encodedForKey() throws IOException {
        return id.equals(RSA) && parameters == null ? Der.encode(Der.SEQUENCE, Der.object(id), Der.encode(Der.NULL)) : encoded();
    }

    public byte[] encoded() throws IOException {
        byte[] type = Der.object(id);
        return parameters != null ? Der.encode(Der.SEQUENCE, type, parameters) : hasNull ? Der.encode(Der.SEQUENCE, type, Der.encode(Der.NULL)) : Der.encode(Der.SEQUENCE, type);
    }

    boolean isLike(Algorithm other) {
        return id.equals(other.id) && Arrays.equals(parameters, other.parameters);
    }

    /** The name of what signs or of a key, or the identifier. */
    public String name() {
        return nameOf(id);
    }

    /** The name of an identifier, or the identifier. */
    public static String nameOf(String id) {
        for (String row : NAMES) {
            if (!row.startsWith(id) || row.charAt(id.length()) != ' ') continue;
            int end = row.indexOf(' ', id.length() + 1);
            return row.substring(id.length() + 1, end < 0 ? row.length() : end);
        }
        return id;
    }

    /** The identifier of a name, or null if Java knows none. */
    public static String idOf(String name) {
        if (name.regionMatches(true, 0, "OID.", 0, 4)) return name.substring(4);
        if (!name.isEmpty() && name.charAt(0) >= '0' && name.charAt(0) <= '9') return name;
        for (String row : NAMES) {
            String[] parts = row.split(" ");
            for (int i = 1; i < parts.length; i++) if (parts[i].equalsIgnoreCase(name)) return parts[0];
        }
        return null;
    }

    /** With the parameters that Java writes for the digest of this name. */
    public static Algorithm digest(String name) throws IOException {
        String id = idOf(name);
        if (id == null) throw new IOException("AlgorithmId " + name + " impl not found");
        String its = nameOf(id);
        boolean hasNull = its.equals("RSA") || its.endsWith("withRSA") || its.startsWith("MD") || its.startsWith("SHA") && !its.startsWith("SHAKE") && !its.contains("with");
        return new Algorithm(id, null, hasNull);
    }

    /** A key of RSA or of one of the curves, with the parameters. */
    public static Algorithm key(String id, byte[] parameters) {
        return new Algorithm(id, parameters, parameters == null);
    }
}
