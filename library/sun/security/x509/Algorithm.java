package sun.security.x509;

import java.io.IOException;
import java.util.Arrays;
import sun.security.util.Der;

/** What signs a certificate, or what a key is for. */
public final class Algorithm {
    public static final String RSA = "1.2.840.113549.1.1.1";
    public static final String EC = "1.2.840.10045.2.1";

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
        if (id.equals("1.2.840.113549.1.1.10")) checkPss(new Der(parameters.encoded()));
        return new Algorithm(id, parameters.encoded(), false);
    }

    private static void checkPss(Der in) throws IOException {
        if (in.tag != Der.SEQUENCE) throw new IOException("Invalid encoded PSSParameters");
        for (Der one : in.parts()) {
            switch (one.tag | 0x20) {
                case 0xA0 -> of(one.next());
                case 0xA1 -> {
                    Algorithm mask = of(one.next());
                    if (!mask.id.equals("1.2.840.113549.1.1.8")) throw new IOException("Only MGF1 mgf is supported");
                    if (mask.parameters == null) throw new IOException("Missing MGF1 parameters");
                    checkDigest(of(new Der(mask.parameters)));
                }
                case 0xA2 -> {
                    if (one.next().number() < 0) throw new IOException("Negative value for saltLength");
                }
                case 0xA3 -> {
                    int trailer = one.next().number();
                    if (trailer != 1) throw new IOException("Unsupported trailerField value " + trailer);
                }
                default -> throw new IOException("Invalid encoded PSSParameters");
            }
        }
    }

    private static void checkDigest(Algorithm digest) throws IOException {
        switch (digest.id) {
            case "1.3.14.3.2.26", "2.16.840.1.101.3.4.2.1", "2.16.840.1.101.3.4.2.2", "2.16.840.1.101.3.4.2.3", "2.16.840.1.101.3.4.2.4", "2.16.840.1.101.3.4.2.5", "2.16.840.1.101.3.4.2.6" -> { }
            default -> throw new IOException("Unrecognized message digest algorithm " + digest.name());
        }
    }

    /** Java gives a key of RSA the NULL that it should have. */
    public byte[] encodedForKey() throws IOException {
        return id.equals(RSA) && parameters == null ? Der.encode(Der.SEQUENCE, Der.object(id), Der.encode(Der.NULL)) : encoded();
    }

    byte[] encoded() throws IOException {
        byte[] type = Der.object(id);
        return parameters != null ? Der.encode(Der.SEQUENCE, type, parameters) : hasNull ? Der.encode(Der.SEQUENCE, type, Der.encode(Der.NULL)) : Der.encode(Der.SEQUENCE, type);
    }

    boolean isLike(Algorithm other) {
        return id.equals(other.id) && Arrays.equals(parameters, other.parameters);
    }

    /** The name of what signs or of a key, or the identifier. */
    public String name() {
        return switch (id) {
            case RSA -> "RSA";
            case "1.2.840.113549.1.1.2" -> "MD2withRSA";
            case "1.2.840.113549.1.1.4" -> "MD5withRSA";
            case "1.2.840.113549.1.1.5" -> "SHA1withRSA";
            case "1.2.840.113549.1.3.1" -> "DiffieHellman";
            case "1.2.840.113549.1.1.7" -> "OAEP";
            case "1.2.840.113549.1.1.8" -> "MGF1";
            case "1.2.840.113549.1.1.9" -> "PSpecified";
            case "1.2.840.113549.1.1.10" -> "RSASSA-PSS";
            case "1.2.840.113549.1.1.11" -> "SHA256withRSA";
            case "1.2.840.113549.1.1.12" -> "SHA384withRSA";
            case "1.2.840.113549.1.1.13" -> "SHA512withRSA";
            case "1.2.840.113549.1.1.14" -> "SHA224withRSA";
            case "1.2.840.113549.1.1.15" -> "SHA512/224withRSA";
            case "1.2.840.113549.1.1.16" -> "SHA512/256withRSA";
            case EC -> "EC";
            case "1.2.840.10045.4.1" -> "SHA1withECDSA";
            case "1.2.840.10045.4.3" -> "SpecifiedSHA2withECDSA";
            case "1.2.840.10045.4.3.1" -> "SHA224withECDSA";
            case "1.2.840.10045.4.3.2" -> "SHA256withECDSA";
            case "1.2.840.10045.4.3.3" -> "SHA384withECDSA";
            case "1.2.840.10045.4.3.4" -> "SHA512withECDSA";
            case "1.2.840.10040.4.1" -> "DSA";
            case "1.2.840.10040.4.3" -> "SHA1withDSA";
            case "2.16.840.1.101.3.4.3.1" -> "SHA224withDSA";
            case "2.16.840.1.101.3.4.3.2" -> "SHA256withDSA";
            case "2.16.840.1.101.3.4.3.3" -> "SHA384withDSA";
            case "2.16.840.1.101.3.4.3.4" -> "SHA512withDSA";
            case "2.16.840.1.101.3.4.3.5" -> "SHA3-224withDSA";
            case "2.16.840.1.101.3.4.3.6" -> "SHA3-256withDSA";
            case "2.16.840.1.101.3.4.3.7" -> "SHA3-384withDSA";
            case "2.16.840.1.101.3.4.3.8" -> "SHA3-512withDSA";
            case "2.16.840.1.101.3.4.3.9" -> "SHA3-224withECDSA";
            case "2.16.840.1.101.3.4.3.10" -> "SHA3-256withECDSA";
            case "2.16.840.1.101.3.4.3.11" -> "SHA3-384withECDSA";
            case "2.16.840.1.101.3.4.3.12" -> "SHA3-512withECDSA";
            case "2.16.840.1.101.3.4.3.13" -> "SHA3-224withRSA";
            case "2.16.840.1.101.3.4.3.14" -> "SHA3-256withRSA";
            case "2.16.840.1.101.3.4.3.15" -> "SHA3-384withRSA";
            case "2.16.840.1.101.3.4.3.16" -> "SHA3-512withRSA";
            case "2.16.840.1.101.3.4.3.17" -> "ML-DSA-44";
            case "2.16.840.1.101.3.4.3.18" -> "ML-DSA-65";
            case "2.16.840.1.101.3.4.3.19" -> "ML-DSA-87";
            case "1.3.101.110" -> "X25519";
            case "1.3.101.111" -> "X448";
            case "1.3.101.112" -> "Ed25519";
            case "1.3.101.113" -> "Ed448";
            case "1.3.14.3.2.7" -> "DES/CBC";
            case "1.3.14.3.2.12" -> "DSA";
            case "1.3.14.3.2.13" -> "SHA1withDSA";
            case "1.3.14.3.2.15" -> "SHA1withRSA";
            case "1.3.14.3.2.17" -> "DESede";
            case "1.3.14.3.2.26" -> "SHA-1";
            case "1.3.14.3.2.27" -> "SHA1withDSA";
            case "1.3.14.3.2.29" -> "SHA1withRSA";
            default -> id;
        };
    }
}
