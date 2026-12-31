package sun.security.x509;

import java.io.IOException;
import java.security.InvalidKeyException;
import java.security.PublicKey;
import java.security.SignatureException;
import sun.security.ec.ECPublicKeyImpl;
import sun.security.rsa.RSAPublicKeyImpl;
import sun.security.util.Der;

/** The system checks signatures. */
final class Signatures {
    private static final String SHA1 = "1.3.14.3.2.26";

    private Signatures() {}

    static void verify(byte[] signed, byte[] signature, Algorithm algorithm, PublicKey key) throws InvalidKeyException, SignatureException {
        if (key == null) throw new InvalidKeyException("Key must not be null");
        String name = algorithm.name();
        boolean isPss = name.equals("RSASSA-PSS");
        boolean isRsa = isPss || name.endsWith("withRSA");
        if (!isRsa && !name.endsWith("withECDSA") || isPss && pssDigest(algorithm) == null) throw Der.stop("a signature with " + name);
        if (!(key instanceof X509Key its)) throw Der.stop("a public key of the program");
        if (isRsa != its instanceof RSAPublicKeyImpl) throw new InvalidKeyException("No installed provider supports this key: " + key.getClass().getName());
        if (its instanceof RSAPublicKeyImpl rsa) {
            int size = (rsa.getModulus().bitLength() + 7) / 8;
            if (signature.length != size) throw new SignatureException("Bad signature length: got " + signature.length + " but was expecting " + size);
        }
        if (its instanceof ECPublicKeyImpl point && !point.curve().isUsed()) throw new SignatureException("Curve not supported: " + point.curve());
        if (!isRsa) checkPair(signature);
        String digest = isPss ? pssDigest(algorithm) : name.substring(0, name.indexOf("with"));
        int result = check(isRsa, its.point(), (isPss ? "RSASignatureMessagePSS" : isRsa ? "RSASignatureMessagePKCS1v15" : "ECDSASignatureMessageX962") + digest, signed, signature);
        if (result < 0) throw Der.stop("a signature with " + name + " and this key");
        if (result == 0) throw new SignatureException("Signature does not match.");
    }

    /** Two numbers in a sequence, each written in the only right way. */
    private static void checkPair(byte[] signature) throws SignatureException {
        try {
            int at = start(signature, 0, Der.SEQUENCE);
            if (end(signature, 0) != signature.length) throw new IOException("Invalid encoding for signature");
            for (int i = 0; i < 2; i++) {
                int from = start(signature, at, Der.INTEGER);
                int end = end(signature, at);
                if (from == end || end - from > 1 && signature[from] == 0 && signature[from + 1] >= 0) throw new IOException("Invalid encoding: redundant leading 0s");
                at = end;
            }
            if (at != signature.length) throw new IOException("Invalid encoding for signature");
        } catch (IOException e) {
            throw new SignatureException("Invalid encoding for signature", e);
        }
    }

    /** Where the content of a value begins. */
    private static int start(byte[] all, int at, int tag) throws IOException {
        if (at + 2 > all.length || all[at] != tag) throw new IOException("Invalid encoding for signature");
        int size = all[at + 1] & 0xFF;
        // None has more than 255 bytes, and one with fewer than 128 has no byte for them.
        if (size < 0x80) return at + 2;
        if (size != 0x81 || at + 3 > all.length || all[at + 2] >= 0) throw new IOException("Invalid encoding for signature");
        return at + 3;
    }

    private static int end(byte[] all, int at) throws IOException {
        int start = start(all, at, all[at]);
        int end = start + (all[start - 1] & 0xFF);
        if (end > all.length) throw new IOException("Invalid encoding for signature");
        return end;
    }

    /** Null unless the mask is of the same digest and the salt is as long as it, which is all that the system can check. */
    private static String pssDigest(Algorithm algorithm) {
        if (algorithm.parameters == null) return null;
        String digest = SHA1;
        String mask = SHA1;
        int salt = 20;
        try {
            for (Der one : new Der(algorithm.parameters).parts()) {
                switch (one.tag & 0x1F) {
                    case 0 -> digest = Algorithm.of(one.next()).id;
                    case 1 -> mask = Algorithm.of(new Der(Algorithm.of(one.next()).parameters)).id;
                    case 2 -> salt = one.next().number();
                    default -> { }
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        String name = switch (digest) {
            case SHA1 -> "SHA1";
            case "2.16.840.1.101.3.4.2.4" -> "SHA224";
            case "2.16.840.1.101.3.4.2.1" -> "SHA256";
            case "2.16.840.1.101.3.4.2.2" -> "SHA384";
            case "2.16.840.1.101.3.4.2.3" -> "SHA512";
            default -> null;
        };
        return name != null && mask.equals(digest) && salt == (digest.equals(SHA1) ? 20 : Integer.parseInt(name.substring(3)) / 8) ? name : null;
    }

    /** In src/tls.c. */
    private static native int check(boolean isRsa, byte[] key, String algorithm, byte[] signed, byte[] signature);
}
