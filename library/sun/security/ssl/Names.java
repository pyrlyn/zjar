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
import javax.net.ssl.SSLProtocolException;
import sun.net.www.Handlers;
import sun.security.provider.certpath.SunCertPathBuilderException;
import sun.security.validator.ValidatorException;
import sun.security.x509.X500Name;

/** What Java says about certificates. The system decides, and this finds the words. */
public final class Names {
    private static final int NOT_TRUSTED = -67843;
    private static final int EXPIRED = -67818;
    private static final int NOT_YET = -67819;
    private static final int MAY_NOT_SIGN = -67604;
    private static final int IS_NONE_THAT_SIGNS = -67605;
    private static final int NO_CHAIN = -25318;
    private static final int DNS = 0x82;
    private static final int ADDRESS = 0x87;
    private static final String UNEXPECTED = "unexpected_message";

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

    /** Without a cause. */
    static SSLException problem(String alert, String text) {
        text = "(" + alert + ") " + text;
        return alert.equals("internal_error") ? new SSLException(text) : new SSLHandshakeException(text);
    }

    /** What Java tells the server about a certificate that it does not take. */
    static String alertFor(CertificateException problem) {
        if (!(problem.getCause() instanceof CertPathValidatorException cause) || !(cause.getReason() instanceof CertPathValidatorException.BasicReason reason)) return "certificate_unknown";
        return switch (reason) {
            case EXPIRED -> "certificate_expired";
            case NOT_YET_VALID, INVALID_SIGNATURE -> "bad_certificate";
            case ALGORITHM_CONSTRAINED -> "unsupported_certificate";
            case REVOKED -> "certificate_revoked";
            case UNDETERMINED_REVOCATION_STATUS -> "bad_certificate_status_response";
            default -> "certificate_unknown";
        };
    }

    private static CertificateException invalid(String text) {
        CertPathValidatorException cause = new CertPathValidatorException(text);
        return new ValidatorException("PKIX path validation failed: " + cause, cause);
    }

    static SSLException untrusted(int code) {
        return switch (code) {
            case NOT_TRUSTED, NO_CHAIN -> {
                SunCertPathBuilderException cause = new SunCertPathBuilderException("unable to find valid certification path to requested target");
                yield problem("certificate_unknown", new ValidatorException("PKIX path building failed: " + cause, cause));
            }
            case EXPIRED -> problem("certificate_expired", invalid("validity check failed"));
            case NOT_YET -> problem("bad_certificate", invalid("validity check failed"));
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

    static void check(String host, X509Certificate certificate) throws CertificateException {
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
    public static boolean matches(String host, String pattern) {
        int star = pattern.lastIndexOf('*');
        // Not for all names, and not in the last part.
        if (star >= 0) {
            int dot = pattern.indexOf('.', star);
            if (dot < 0 || dot == pattern.length() - 1) return false;
        }
        // Neither side has empty parts in Java.
        if (("." + pattern + ".").contains("..")) return false;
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
    /** The number of the alert that an error of the system stands for, or -1. */
    static int alert(int code) {
        return switch (code) {
            case -9819 -> 10;
            case -9820 -> 20;
            case -9821 -> 21;
            case -9822 -> 22;
            case -9823 -> 30;
            case -9824 -> 40;
            case -9825 -> 42;
            case -9826 -> 43;
            case -9827 -> 44;
            case -9828 -> 45;
            case -9829 -> 46;
            case -9831 -> 48;
            case -9832 -> 49;
            case -9833 -> 50;
            case -9834 -> 51;
            case -9835 -> 60;
            case -9836 -> 70;
            case -9837 -> 71;
            case -9838 -> 80;
            default -> -1;
        };
    }

    private static String alertName(int number) {
        return switch (number) {
            case 0 -> "close_notify";
            case 10 -> UNEXPECTED;
            case 20 -> "bad_record_mac";
            case 21 -> "decryption_failed";
            case 22 -> "record_overflow";
            case 30 -> "decompression_failure";
            case 40 -> "handshake_failure";
            case 41 -> "no_certificate";
            case 42 -> "bad_certificate";
            case 43 -> "unsupported_certificate";
            case 44 -> "certificate_revoked";
            case 45 -> "certificate_expired";
            case 46 -> "certificate_unknown";
            case 47 -> "illegal_parameter";
            case 48 -> "unknown_ca";
            case 49 -> "access_denied";
            case 50 -> "decode_error";
            case 51 -> "decrypt_error";
            case 60 -> "export_restriction";
            case 70 -> "protocol_version";
            case 71 -> "insufficient_security";
            case 80 -> "internal_error";
            case 86 -> "inappropriate_fallback";
            case 90 -> "user_canceled";
            case 100 -> "no_renegotiation";
            case 109 -> "missing_extension";
            case 110 -> "unsupported_extension";
            case 111 -> "certificate_unobtainable";
            case 112 -> "unrecognized_name";
            case 113 -> "bad_certificate_status_response";
            case 114 -> "bad_certificate_hash_value";
            case 115 -> "unknown_psk_identity";
            case 116 -> "certificate_required";
            case 120 -> "no_application_protocol";
            default -> null;
        };
    }

    private static boolean isForHandshake(int number) {
        return number >= 40 && number != 80 && number != 86 && number != 90;
    }

    /** For one that ends the connection. */
    static SSLException fatal(int number) {
        String name = alertName(number);
        String text = "(" + name + ") Received fatal " + (number == 90 ? "close_notify alert" : "alert: " + name);
        return number == 10 ? new SSLProtocolException(text) : isForHandshake(number) ? new SSLHandshakeException(text) : new SSLException(text);
    }

    /** What an alert during the handshake means, or null if it goes on. */
    static SSLException handshakeAlert(boolean fatal, int number) {
        String name = alertName(number);
        if (name == null) return new SSLProtocolException("(" + UNEXPECTED + ") Unknown alert description (" + number + ")");
        if (number == 0) return new SSLProtocolException("(" + UNEXPECTED + ") Received close_notify during handshake");
        if (fatal) return fatal(number);
        return isForHandshake(number) ? new SSLHandshakeException("(handshake_failure) Received handshake warning: " + name) : null;
    }
}
