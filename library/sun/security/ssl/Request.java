package sun.security.ssl;

import java.io.IOException;
import java.security.PublicKey;
import java.security.interfaces.ECKey;
import java.util.ArrayList;
import java.util.List;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.security.auth.x500.X500Principal;

/** A server that wants to know who the client is (RFC 5246, 7.4.4): the types of keys that it takes, the signatures, and whom it trusts. */
final class Request {
    private final byte[] bytes;
    private int at;
    private final byte[] types;
    /** Two bytes for each. */
    private final byte[] schemes;
    private final byte[] names;

    Request(byte[] bytes) throws SSLException {
        this.bytes = bytes;
        types = part(1);
        schemes = part(2);
        names = part(2);
        if (schemes.length == 0 || schemes.length % 2 != 0) throw Names.problem("illegal_parameter", "Invalid CertificateRequest handshake message: incomplete signature algorithms");
    }

    /** With its size in so many bytes before it. */
    private byte[] part(int count) throws SSLException {
        int size = 0;
        while (count-- > 0) size = size << 8 | (at < bytes.length ? bytes[at++] & 0xFF : 0);
        if (size > bytes.length - at) throw Names.problem("decode_error", "Invalid CertificateRequest handshake message");
        byte[] part = java.util.Arrays.copyOfRange(bytes, at, at + size);
        at += size;
        return part;
    }

    /** The type of the key, or null for a signature that Java does not make. */
    private static String keyType(int scheme) {
        return switch (scheme) {
            case 0x0401, 0x0501, 0x0601, 0x0301, 0x0804, 0x0805, 0x0806 -> "RSA";
            case 0x0809, 0x080A, 0x080B -> "RSASSA-PSS";
            case 0x0403, 0x0503, 0x0603, 0x0303 -> "EC";
            case 0x0402 -> "DSA";
            case 0x0807, 0x0808 -> "EdDSA";
            default -> null;
        };
    }

    private boolean isWanted(String type) {
        int number = switch (type) {
            case "RSA", "RSASSA-PSS" -> 1;
            case "DSA" -> 2;
            default -> 64;
        };
        for (byte one : types) if (one == number) return true;
        return false;
    }

    /** In the order of the server. */
    String[] keyTypes() {
        List<String> all = new ArrayList<>();
        for (int i = 0; i < schemes.length; i += 2) {
            String type = keyType(scheme(i));
            if (type != null && isWanted(type) && !all.contains(type)) all.add(type);
        }
        return all.toArray(new String[0]);
    }

    private int scheme(int at) {
        return (schemes[at] & 0xFF) << 8 | schemes[at + 1] & 0xFF;
    }

    /** Before anybody is asked. */
    void check() throws SSLException {
        for (int i = 0; i < schemes.length; i += 2) if (keyType(scheme(i)) != null) return;
        throw Names.problem("handshake_failure", "No supported signature algorithm");
    }

    X500Principal[] issuers() throws SSLException {
        List<X500Principal> all = new ArrayList<>();
        for (int i = 0; i + 2 <= names.length;) {
            int size = (names[i] & 0xFF) << 8 | names[i + 1] & 0xFF;
            i += 2;
            if (size > names.length - i) throw Names.problem("decode_error", "Invalid CertificateRequest handshake message");
            all.add(new X500Principal(java.util.Arrays.copyOfRange(names, i, i + size)));
            i += size;
        }
        return all.toArray(new X500Principal[0]);
    }

    /** What certificates can be signed with, by their names in Java. */
    List<String> algorithms() {
        List<String> all = new ArrayList<>();
        for (int i = 0; i < schemes.length; i += 2) {
            int scheme = scheme(i);
            String digest = switch (scheme >> 8) {
                case 2 -> "SHA1";
                case 3 -> "SHA224";
                case 4 -> "SHA256";
                case 5 -> "SHA384";
                case 6 -> "SHA512";
                default -> null;
            };
            String key = switch (scheme & 0xFF) {
                case 1 -> "RSA";
                case 2 -> "DSA";
                case 3 -> "ECDSA";
                default -> null;
            };
            if (digest != null && key != null) all.add(digest + "with" + key);
            else if (scheme == 0x0807) all.add("Ed25519");
            else if (scheme == 0x0808) all.add("Ed448");
            else if (scheme >= 0x0804 && scheme <= 0x080B) all.add("RSASSA-PSS");
        }
        return all;
    }

    /** Whether the server takes keys of that type. */
    boolean isFor(String type) {
        for (String one : keyTypes()) if (one.equals(type)) return true;
        return false;
    }

    /** Whether there is a signature for that key that the server takes and the system makes. */
    void check(PublicKey key) throws SSLException {
        boolean isRsa = !(key instanceof ECKey);
        int curve = key instanceof ECKey ec ? switch (Identity.size(ec)) {
            case 256 -> 0x0403;
            case 384 -> 0x0503;
            default -> 0x0603;
        } : 0;
        boolean isTaken = false;
        for (int i = 0; i < schemes.length; i += 2) {
            int scheme = scheme(i);
            if (isRsa ? scheme == 0x0401 || scheme == 0x0501 || scheme == 0x0601 || scheme == 0x0201 : scheme == curve) return;
            // Java makes this one with each curve.
            if (isRsa ? "RSA".equals(keyType(scheme)) : scheme == 0x0303) isTaken = true;
        }
        if (isTaken) throw new SSLHandshakeException("macOS makes none of the signatures that the server takes from a key of " + key.getAlgorithm());
        throw Names.problem("internal_error", "No supported CertificateVerify signature algorithm for " + key.getAlgorithm() + "  key");
    }
}
