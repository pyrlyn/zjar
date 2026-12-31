package sun.security.x509;

import java.io.IOException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import sun.security.util.Der;
import sun.security.validator.ValidatorException;

/** Whether the certificate of the other side is one for TLS. */
public final class Purposes {
    private static final String KIND = "2.16.840.1.113730.1.1";
    private static final String USAGE = "2.5.29.15";
    private static final String PURPOSES = "2.5.29.37";
    private static final String BASIC = "2.5.29.19";
    private static final String OTHER_NAMES = "2.5.29.17";
    private static final String ANY = "2.5.29.37.0";
    /** The last two are from the time of weak ciphers. */
    private static final List<String> SERVER = List.of("1.3.6.1.5.5.7.3.1", ANY, "1.3.6.1.4.1.311.10.3.3", "2.16.840.1.113730.4.1");
    private static final List<String> CLIENT = List.of("1.3.6.1.5.5.7.3.2", ANY);
    private static final int SIGNATURES = 0;
    private static final int KEYS = 2;
    private static final int AGREEMENT = 4;

    private Purposes() {}

    public static void check(X509Certificate one, String how, boolean isServer, boolean isSimple) throws CertificateException {
        Set<String> unknown = critical(one);
        if (!isServer) {
            need(one, SIGNATURES, "digital signatures");
        } else {
            switch (how) {
                case "DHE_DSS", "DHE_RSA", "ECDHE_ECDSA", "ECDHE_RSA", "RSA_EXPORT", "UNKNOWN" -> need(one, SIGNATURES, "digital signatures");
                case "RSA" -> need(one, KEYS, "key encipherment");
                case "DH_DSS", "DH_RSA", "ECDH_ECDSA", "ECDH_RSA" -> need(one, AGREEMENT, "key agreement");
                default -> throw new CertificateException("Unknown authType: " + how);
            }
        }
        List<String> purposes = one.getExtendedKeyUsage();
        if (purposes != null && Collections.disjoint(purposes, isServer ? SERVER : CLIENT)) {
            throw new ValidatorException("Extended key usage does not permit use for TLS " + (isServer ? "server" : "client") + " authentication", null);
        }
        if (!isOfKind(one, isServer ? 1 : 0)) throw new ValidatorException("Netscape cert type does not permit use for SSL " + (isServer ? "server" : "client"), null);
        for (String known : new String[] {USAGE, PURPOSES, KIND}) unknown.remove(known);
        // The others have looked at the rest already.
        if (isSimple && !unknown.isEmpty()) throw new CertificateException("Certificate contains unsupported critical extensions: " + unknown);
    }

    /** Those that everybody must know. The two kinds of checks know these. */
    static Set<String> critical(X509Certificate one) {
        Set<String> critical = one.getCriticalExtensionOIDs();
        // The set of the certificate itself, as in Java: its order is seen in messages.
        Set<String> all = critical == null ? new HashSet<>() : critical;
        all.remove(BASIC);
        all.remove(OTHER_NAMES);
        return all;
    }

    static void noneLeft(Set<String> unknown) throws ValidatorException {
        if (!unknown.isEmpty()) throw new ValidatorException("Certificate contains unknown critical extensions: " + unknown, null);
    }

    /** Netscape had an extension of its own for this. */
    static boolean isOfKind(X509Certificate one, int bit) throws CertificateException {
        try {
            Der value = Paths.value(one, KIND);
            if (value == null) return true;
            boolean[] bits = value.bits(Der.BITS);
            return bits.length > bit && bits[bit];
        } catch (IOException e) {
            throw new CertificateException("Invalid certificate extension", e);
        }
    }

    private static void need(X509Certificate one, int bit, String what) throws ValidatorException {
        boolean[] usage = one.getKeyUsage();
        if (usage != null && !(usage.length > bit && usage[bit])) throw new ValidatorException("KeyUsage does not allow " + what, null);
    }
}
