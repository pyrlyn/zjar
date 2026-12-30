package sun.security.ssl;

import java.security.cert.CertPathValidatorException;
import java.security.cert.CertificateException;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import sun.security.provider.certpath.SunCertPathBuilderException;
import sun.security.validator.ValidatorException;

/** What Java says about certificates. The system decides, and this finds the words. */
final class Names {
    private static final int NOT_TRUSTED = -67843;
    private static final int EXPIRED = -67818;
    private static final int NOT_YET = -67819;
    private static final int MAY_NOT_SIGN = -67604;
    private static final int IS_NONE_THAT_SIGNS = -67605;
    private static final int DNS = 0x82;
    private static final int ADDRESS = 0x87;

    private Names() {}

    /** Whether it is an address and not a name. */
    static boolean isAddress(String host) {
        if (host.indexOf(':') >= 0) return true;
        boolean dots = false;
        for (int i = 0; i < host.length(); i++) {
            char c = host.charAt(i);
            if (c == '.') dots = true;
            else if (c < '0' || c > '9') return false;
        }
        return dots;
    }

    private static SSLException problem(String alert, CertificateException cause) {
        SSLException problem = new SSLHandshakeException("(" + alert + ") " + cause.getMessage());
        problem.initCause(cause);
        return problem;
    }

    private static CertificateException invalid(String text) {
        CertPathValidatorException cause = new CertPathValidatorException(text);
        return new ValidatorException("PKIX path validation failed: " + cause, cause);
    }

    static SSLException untrusted(int code) {
        return switch (code) {
            case NOT_TRUSTED -> {
                SunCertPathBuilderException cause = new SunCertPathBuilderException("unable to find valid certification path to requested target");
                yield problem("certificate_unknown", new ValidatorException("PKIX path building failed: " + cause, cause));
            }
            case EXPIRED -> problem("certificate_expired", invalid("validity check failed"));
            case NOT_YET -> problem("certificate_unknown", invalid("validity check failed"));
            case MAY_NOT_SIGN, IS_NONE_THAT_SIGNS -> problem("certificate_unknown", invalid("basic constraints check failed: this is not a CA certificate"));
            default -> problem("certificate_unknown", invalid("macOS refuses the certificate with error " + code));
        };
    }

    static SSLException otherName(String host, byte[] certificate) {
        int kinds = kinds(certificate);
        String text;
        if (isAddress(host)) text = kinds == 0 ? "No subject alternative names present" : "No subject alternative names matching IP address " + host + " found";
        else text = (kinds & 1) != 0 ? "No subject alternative DNS name matching " + host + " found." : "No name matching " + host + " found";
        return problem("certificate_unknown", new CertificateException(text));
    }

    /** Whether there are other names of the subject: 1 for names, 2 for addresses. Reads no further than the bytes go. */
    private static int kinds(byte[] all) {
        for (int i = 0; i + 5 < all.length; i++) {
            // The identifier 2.5.29.17.
            if (all[i] != 6 || all[i + 1] != 3 || all[i + 2] != 0x55 || all[i + 3] != 0x1D || all[i + 4] != 0x11) continue;
            int at = i + 5;
            // Whether it must be understood, then the bytes, then the list.
            if (all[at] == 1) at += 3;
            at = inside(all, inside(all, at));
            int kinds = 0;
            while (at < all.length) {
                int kind = all[at] & 0xFF;
                if (kind < 0x80 || kind > 0xA8) break;
                kinds |= kind == DNS ? 1 : kind == ADDRESS ? 2 : 0;
                int start = inside(all, at);
                at = start + size(all, at);
            }
            return kinds;
        }
        return 0;
    }

    private static int inside(byte[] all, int at) {
        if (at + 1 >= all.length) return all.length;
        return at + 2 + (all[at + 1] < 0 ? all[at + 1] & 3 : 0);
    }

    private static int size(byte[] all, int at) {
        int start = inside(all, at);
        if (start > all.length) return all.length;
        int size = all[at + 1] < 0 ? 0 : all[at + 1];
        if (all[at + 1] < 0) for (int i = at + 2; i < start; i++) size = size << 8 | all[i] & 0xFF;
        return Math.min(size, all.length);
    }

    /** What the other side says before it hangs up. */
    static String alert(int code) {
        return switch (code) {
            case -9819 -> "unexpected_message";
            case -9820 -> "bad_record_mac";
            case -9821 -> "decryption_failed";
            case -9822 -> "record_overflow";
            case -9823 -> "decompression_failure";
            case -9824 -> "handshake_failure";
            case -9825 -> "bad_certificate";
            case -9826 -> "unsupported_certificate";
            case -9827 -> "certificate_revoked";
            case -9828 -> "certificate_expired";
            case -9829 -> "certificate_unknown";
            case -9831 -> "unknown_ca";
            case -9832 -> "access_denied";
            case -9833 -> "decode_error";
            case -9834 -> "decrypt_error";
            case -9835 -> "export_restriction";
            case -9836 -> "protocol_version";
            case -9837 -> "insufficient_security";
            case -9838 -> "internal_error";
            default -> null;
        };
    }
}
