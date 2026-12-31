package sun.security.ssl;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.security.cert.CertPathValidatorException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.StringTokenizer;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import sun.net.www.Handlers;
import sun.security.provider.certpath.SunCertPathBuilderException;
import sun.security.validator.ValidatorException;
import sun.security.x509.X500Name;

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

    /** Whether it is an address and not a name. One to four numbers are one too, of which the last fills all that is left. */
    static boolean isAddress(String host) {
        if (host.indexOf(':') >= 0) {
            try {
                InetAddress.getByName(host);
                return true;
            } catch (UnknownHostException e) {
                return false;
            }
        }
        if (host.isEmpty() || host.length() > 15) return false;
        int parts = 1;
        long number = -1;
        for (int i = 0; i < host.length(); i++) {
            char c = host.charAt(i);
            if (c == '.') {
                if (number < 0 || number > 255 || ++parts > 4) return false;
                number = -1;
            } else if (c >= '0' && c <= '9') {
                number = Math.max(number, 0) * 10 + c - '0';
            } else {
                return false;
            }
        }
        return number >= 0 && number < 1L << 8 * (5 - parts);
    }

    /** Whether each part has only letters, digits and lines between them. */
    private static boolean isName(String host) {
        int part = 0;
        for (int i = 0; i <= host.length(); i++) {
            char c = i < host.length() ? host.charAt(i) : '.';
            if (c > 127) Handlers.stop("the name of a server with letters that are not of ASCII");
            if (c == '.') {
                if (part == 0 || part > 63 || host.charAt(i - 1) == '-') return false;
                part = 0;
            } else {
                if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '-' && part > 0)) return false;
                part++;
            }
        }
        return true;
    }

    static SSLException problem(String alert, CertificateException cause) {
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

    /** The same for a program that decides about certificates itself. The system then says nothing about names. */
    static SSLException otherName(String host, X509Certificate certificate) {
        try {
            check(host, certificate);
            return null;
        } catch (CertificateException e) {
            return problem("certificate_unknown", e);
        }
    }

    private static void check(String host, X509Certificate certificate) throws CertificateException {
        Collection<List<?>> names = certificate.getSubjectAlternativeNames();
        boolean isAddress = isAddress(host);
        if (!isAddress && !isName(host)) throw new CertificateException("Illegal given domain name: " + host);
        boolean seen = false;
        if (names != null) {
            for (List<?> name : names) {
                if ((Integer) name.get(0) != (isAddress ? 7 : 2)) continue;
                seen = true;
                String text = (String) name.get(1);
                if (isAddress ? isSame(host, text) : matches(host, text)) return;
            }
        }
        if (isAddress) throw new CertificateException(names == null ? "No subject alternative names present" : "No subject alternative names matching IP address " + host + " found");
        if (seen) throw new CertificateException("No subject alternative DNS name matching " + host + " found.");
        String common = new X500Name(certificate.getSubjectX500Principal().getEncoded()).commonName();
        if (common == null || !matches(host, common)) throw new CertificateException("No name matching " + host + " found");
    }

    private static boolean isSame(String host, String address) {
        try {
            return host.equalsIgnoreCase(address) || InetAddress.getByName(host).equals(InetAddress.getByName(address));
        } catch (UnknownHostException e) {
            return false;
        }
    }

    /** Whether the name is one of those that the pattern is for. A star is for any letters without a dot. */
    static boolean matches(String host, String pattern) {
        int star = pattern.lastIndexOf('*');
        // Not for all names, and not in the last part.
        if (star >= 0) {
            int dot = pattern.indexOf('.', star);
            if (dot < 0 || dot == pattern.length() - 1) return false;
        }
        StringTokenizer names = new StringTokenizer(host.toLowerCase(Locale.ENGLISH), ".");
        StringTokenizer patterns = new StringTokenizer(pattern.toLowerCase(Locale.ENGLISH), ".");
        if (names.countTokens() != patterns.countTokens()) return false;
        while (names.hasMoreTokens()) if (!isLike(names.nextToken(), patterns.nextToken())) return false;
        return true;
    }

    private static boolean isLike(String part, String pattern) {
        int star = pattern.indexOf('*');
        if (star < 0) return part.equals(pattern);
        // The letters behind such a part are others.
        if (part.startsWith("xn--") && pattern.length() > 1) return false;
        if (!part.startsWith(pattern.substring(0, star))) return false;
        part = part.substring(star);
        for (int next; (next = pattern.indexOf('*', star + 1)) >= 0; star = next) {
            String middle = pattern.substring(star + 1, next);
            int at = part.indexOf(middle);
            if (at < 0) return false;
            part = part.substring(at + middle.length());
        }
        return part.endsWith(pattern.substring(star + 1));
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
