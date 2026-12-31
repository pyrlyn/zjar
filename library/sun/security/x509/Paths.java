package sun.security.x509;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.InvalidAlgorithmParameterException;
import java.security.PublicKey;
import java.security.cert.CertPathValidatorException;
import java.security.cert.CertPathValidatorException.BasicReason;
import java.security.cert.CertPathValidatorException.Reason;
import java.security.cert.CertificateException;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateNotYetValidException;
import java.security.cert.PKIXReason;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.security.auth.x500.X500Principal;
import sun.security.provider.certpath.SunCertPathBuilderException;
import sun.security.util.Der;
import sun.security.validator.ValidatorException;

/** Whether certificates lead to one that the program trusts (RFC 5280, section 6). */
public final class Paths {
    static final String POLICIES = "2.5.29.32";
    static final String MAPPINGS = "2.5.29.33";
    static final String LIMITS_OF_POLICIES = "2.5.29.36";
    static final String NO_ANY_POLICY = "2.5.29.54";
    static final String NAMES = "2.5.29.30";
    private static final String OWN_KEY = "2.5.29.14";
    private static final String KEY_OF_ISSUER = "2.5.29.35";
    private static final String USAGE = "2.5.29.15";
    private static final String BASIC = "2.5.29.19";
    private static final String OTHER_NAMES = "2.5.29.17";
    private static final String PURPOSES = "2.5.29.37";
    private static final int SIGNS_CERTIFICATES = 5;
    /** How many may be between the first one and the one that is trusted, if the program does not say it. */
    private static final int LONGEST = 5;

    private Paths() {}

    /** Checks the chain, whose first certificate is that of the other side. Returns it as far as it was needed, with the trusted one at its end. */
    public static X509Certificate[] check(X509Certificate[] chain, Collection<X509Certificate> trusted) throws CertificateException {
        if (trusted.isEmpty()) {
            InvalidAlgorithmParameterException e = new InvalidAlgorithmParameterException("the trustAnchors parameter must be non-empty");
            throw new RuntimeException("Unexpected error: " + e, e);
        }
        X500Principal issuer = null;
        for (int i = 0; i < chain.length; i++) {
            X509Certificate one = chain[i];
            if (issuer != null && !issuer.equals(one.getSubjectX500Principal())) return build(chain, trusted);
            // The first one has to be the trusted one itself. Another one with the name and the key of an authority is as good as it.
            if (i == 0 && trusted.contains(one)) return new X509Certificate[] {one};
            if (i > 0 && isAmong(one, trusted)) return validate(Arrays.copyOf(chain, i), trusted);
            issuer = one.getIssuerX500Principal();
        }
        for (X509Certificate one : trusted) if (one.getSubjectX500Principal().equals(issuer)) return validate(chain, trusted);
        return build(chain, trusted);
    }

    /** The certificate itself, or another one with its name and key. */
    private static boolean isAmong(X509Certificate one, Collection<X509Certificate> trusted) {
        for (X509Certificate other : trusted) {
            if (one.equals(other) || one.getSubjectX500Principal().equals(other.getSubjectX500Principal()) && one.getPublicKey().equals(other.getPublicKey())) return true;
        }
        return false;
    }

    /** By the name, and by the number of the key if both have it. */
    private static boolean canBeFrom(X509Certificate one, X509Certificate by) {
        if (!by.getSubjectX500Principal().equals(one.getIssuerX500Principal())) return false;
        try {
            Der wanted = value(one, KEY_OF_ISSUER);
            Der own = value(by, OWN_KEY);
            if (wanted == null || own == null || !wanted.hasMore()) return true;
            Der number = wanted.next();
            return number.tag != 0x80 || Arrays.equals(number.content(), own.bytes());
        } catch (IOException e) {
            return true;
        }
    }

    /** Whether both have the number of the key, and it is the same. */
    static boolean hasKeyOf(X509Certificate one, X509Certificate by) {
        try {
            Der wanted = value(one, KEY_OF_ISSUER);
            Der own = value(by, OWN_KEY);
            if (wanted == null || own == null || !wanted.hasMore()) return false;
            Der number = wanted.next();
            return number.tag == 0x80 && Arrays.equals(number.content(), own.bytes());
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean isSignedBy(X509Certificate one, X509Certificate by) {
        try {
            one.verify(by.getPublicKey());
            return true;
        } catch (GeneralSecurityException e) {
            return false;
        }
    }

    private static X509Certificate[] validate(X509Certificate[] path, Collection<X509Certificate> trusted) throws ValidatorException {
        CertPathValidatorException problem = null;
        try {
            for (X509Certificate anchor : trusted) {
                if (!canBeFrom(path[path.length - 1], anchor)) continue;
                try {
                    return follow(path, anchor);
                } catch (CertPathValidatorException e) {
                    problem = e;
                }
            }
            throw problem != null ? problem : problem("Path does not chain with any of the trust anchors", PKIXReason.NO_TRUST_ANCHOR);
        } catch (CertPathValidatorException | ValidatorException e) {
            throw new ValidatorException("PKIX path validation failed: " + e, e);
        }
    }

    /** Looks for another order, and leaves out those that do not belong to it. */
    private static X509Certificate[] build(X509Certificate[] chain, Collection<X509Certificate> trusted) throws ValidatorException {
        List<X509Certificate> path = new ArrayList<>();
        path.add(chain[0]);
        X509Certificate[] found;
        try {
            found = extend(path, chain, trusted);
            if (found == null) throw new SunCertPathBuilderException("unable to find valid certification path to requested target");
        } catch (SunCertPathBuilderException | ValidatorException e) {
            throw new ValidatorException("PKIX path building failed: " + e, e);
        }
        return found;
    }

    private static X509Certificate[] extend(List<X509Certificate> path, X509Certificate[] chain, Collection<X509Certificate> trusted) throws ValidatorException {
        X509Certificate last = path.get(path.size() - 1);
        X500Principal issuer = last.getIssuerX500Principal();
        for (X509Certificate anchor : trusted) {
            if (!anchor.getSubjectX500Principal().equals(issuer)) continue;
            try {
                // Only here, not for a chain that is in order.
                anchor.checkValidity();
                return follow(path.toArray(new X509Certificate[0]), anchor);
            } catch (CertPathValidatorException | CertificateExpiredException | CertificateNotYetValidException e) {
                // Perhaps another one.
            }
        }
        int between = 0;
        for (X509Certificate one : path) if (!isSelfIssued(one)) between++;
        if (between > LONGEST) return null;
        for (X509Certificate next : chain) {
            if (!next.getSubjectX500Principal().equals(issuer) || path.contains(next) || next.getBasicConstraints() < 0 || !isSignedBy(last, next)) continue;
            path.add(next);
            X509Certificate[] found = extend(path, chain, trusted);
            if (found != null) return found;
            path.remove(path.size() - 1);
        }
        return null;
    }

    static CertPathValidatorException problem(String message, Reason reason) {
        return problem(message, null, reason);
    }

    static CertPathValidatorException problem(String message, Throwable cause, Reason reason) {
        return new CertPathValidatorException(message, cause, null, -1, reason);
    }

    static boolean isSelfIssued(X509Certificate one) {
        return one.getSubjectX500Principal().equals(one.getIssuerX500Principal());
    }

    /** Checks each certificate from the trusted one to the first one. */
    private static X509Certificate[] follow(X509Certificate[] path, X509Certificate anchor) throws CertPathValidatorException, ValidatorException {
        PublicKey key = anchor.getPublicKey();
        X500Principal issuer = anchor.getSubjectX500Principal();
        Policies policies = new Policies(path.length);
        NameTrees names = new NameTrees();
        int longest = path.length;
        Limits.checkKey(anchor, path[path.length - 1]);
        for (int i = path.length - 1; i >= 0; i--) {
            X509Certificate one = path[i];
            try {
                Limits.check(one);
                boolean[] usage = one.getKeyUsage();
                if (i > 0 && usage != null && !(usage.length > SIGNS_CERTIFICATES && usage[SIGNS_CERTIFICATES])) throw problem("CA key usage check failed: keyCertSign bit is not set", PKIXReason.INVALID_KEY_USAGE);
                if (i > 0) longest = checkBasic(one, longest, i == path.length - 1);
                names.check(one, i == 0);
                policies.check(one, i == 0);
                one.checkValidity(new Date());
                if (!issuer.equals(one.getIssuerX500Principal())) throw problem("subject/issuer name chaining check failed", PKIXReason.NAME_CHAINING);
                one.verify(key);
            } catch (CertPathValidatorException e) {
                throw problem(e.getMessage(), e.getCause() != null ? e.getCause() : e, e.getReason());
            } catch (CertificateException e) {
                throw problem("validity check failed", e, e instanceof CertificateExpiredException ? BasicReason.EXPIRED : BasicReason.NOT_YET_VALID);
            } catch (GeneralSecurityException e) {
                throw problem("signature check failed", e, BasicReason.INVALID_SIGNATURE);
            } catch (IOException e) {
                throw problem(e.getMessage(), e, BasicReason.UNSPECIFIED);
            }
            checkUnknown(one);
            key = one.getPublicKey();
            issuer = one.getSubjectX500Principal();
        }
        checkAnchor(anchor);
        X509Certificate[] all = Arrays.copyOf(path, path.length + 1);
        all[path.length] = anchor;
        return all;
    }

    private static void checkAnchor(X509Certificate anchor) throws ValidatorException {
        String name = "TrustAnchor with subject \"" + anchor.getSubjectX500Principal() + "\" ";
        if (anchor.getVersion() < 3) return;
        if (anchor.getBasicConstraints() < 0) throw new ValidatorException(name + "is not a CA certificate", null);
        boolean[] usage = anchor.getKeyUsage();
        if (usage != null && !(usage.length > SIGNS_CERTIFICATES && usage[SIGNS_CERTIFICATES])) throw new ValidatorException(name + "does not have keyCertSign bit set in KeyUsage extension", null);
    }

    /** Returns how many more may follow. */
    private static int checkBasic(X509Certificate one, int longest, boolean isUpper) throws CertPathValidatorException {
        String failed = "basic constraints check failed: ";
        // An old certificate cannot say what it is for. Java takes one only right below the trusted one.
        if (one.getVersion() < 3 && isUpper && isSelfIssued(one)) return longest;
        int own = one.getBasicConstraints();
        if (own < 0) throw problem(failed + "this is not a CA certificate", PKIXReason.NOT_CA_CERT);
        if (!isSelfIssued(one)) {
            if (longest <= 0) throw problem(failed + "pathLenConstraint violated - this cert must be the last cert in the certification path", PKIXReason.PATH_TOO_LONG);
            longest--;
        }
        return Math.min(longest, own);
    }

    private static void checkUnknown(X509Certificate one) throws CertPathValidatorException {
        Set<String> critical = one.getCriticalExtensionOIDs();
        if (critical == null) return;
        Set<String> left = new HashSet<>(critical);
        for (String known : new String[] {USAGE, BASIC, OTHER_NAMES, PURPOSES, POLICIES, MAPPINGS, LIMITS_OF_POLICIES, NO_ANY_POLICY, NAMES}) left.remove(known);
        if (!left.isEmpty()) throw problem("unrecognized critical extension(s)", PKIXReason.UNRECOGNIZED_CRIT_EXT);
    }

    /** The value of an extension, or null. */
    static Der value(X509Certificate one, String id) throws IOException {
        byte[] value = one.getExtensionValue(id);
        return value == null ? null : new Der(new Der(value).bytes());
    }
}
