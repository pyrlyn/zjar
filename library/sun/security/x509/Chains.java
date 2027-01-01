package sun.security.x509;

import java.security.GeneralSecurityException;
import java.security.cert.CertPathValidatorException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Set;
import sun.security.validator.ValidatorException;

/** The checks of the algorithm `SunX509`: a chain in its order, without names and policies. */
public final class Chains {
    private Chains() {}

    public static X509Certificate[] check(X509Certificate[] chain, Collection<X509Certificate> trusted) throws CertificateException {
        X509Certificate[] all = extend(chain, trusted);
        Date now = new Date();
        int longest = all.length - 1;
        try {
            Limits.checkKey(all[all.length - 1], all[Math.max(all.length - 2, 0)]);
        } catch (CertPathValidatorException e) {
            if (all.length > 1) throw new ValidatorException("Certificate signature algorithm disabled", new CertPathValidatorException(e.getMessage()));
        }
        for (int i = all.length - 2; i >= 0; i--) {
            X509Certificate by = all[i + 1];
            X509Certificate one = all[i];
            try {
                Limits.check(one);
            } catch (CertPathValidatorException e) {
                throw new ValidatorException("Certificate signature algorithm disabled", e);
            }
            one.checkValidity(now);
            if (!one.getIssuerX500Principal().equals(by.getSubjectX500Principal())) throw new ValidatorException("Certificate chaining error", null);
            try {
                one.verify(by.getPublicKey());
            } catch (GeneralSecurityException e) {
                throw new ValidatorException("Certificate signature validation failed", e);
            }
            if (i > 0) longest = checkSigner(one, longest);
        }
        return all;
    }

    private static int checkSigner(X509Certificate one, int longest) throws CertificateException {
        Set<String> unknown = Purposes.critical(one);
        int own = one.getBasicConstraints();
        if (own < 0) throw new ValidatorException("End user tried to act as a CA", null);
        if (!Paths.isSelfIssued(one)) {
            if (longest <= 0) throw new ValidatorException("Violated path length constraints", null);
            longest--;
        }
        boolean[] usage = one.getKeyUsage();
        if (usage != null && !(usage.length > 5 && usage[5])) throw new ValidatorException("Wrong key usage: expected keyCertSign", null);
        unknown.remove("2.5.29.15");
        unknown.remove("2.5.29.37");
        if (!Purposes.isOfKind(one, 5)) throw new ValidatorException("Invalid Netscape CertType extension for SSL CA certificate", null);
        unknown.remove("2.16.840.1.113730.1.1");
        Purposes.noneLeft(unknown);
        return Math.min(longest, own);
    }

    /** As far as the first one that is trusted, or with the one that signed the last. */
    private static X509Certificate[] extend(X509Certificate[] chain, Collection<X509Certificate> trusted) throws ValidatorException {
        List<X509Certificate> all = new ArrayList<>();
        for (X509Certificate one : chain) {
            for (X509Certificate other : trusted) {
                if (!other.equals(one) && !(other.getSubjectX500Principal().equals(one.getSubjectX500Principal()) && other.getIssuerX500Principal().equals(one.getIssuerX500Principal()) && other.getPublicKey().equals(one.getPublicKey()))) continue;
                all.add(other);
                return all.toArray(new X509Certificate[0]);
            }
            all.add(one);
        }
        X509Certificate last = chain[chain.length - 1];
        X509Certificate found = null;
        for (X509Certificate other : trusted) {
            if (!other.getSubjectX500Principal().equals(last.getIssuerX500Principal())) continue;
            // The number of the key decides between several with this name.
            if (Paths.hasKeyOf(last, other)) {
                found = other;
                break;
            }
            if (found == null) found = other;
        }
        if (found != null) {
            all.add(found);
            return all.toArray(new X509Certificate[0]);
        }
        throw new ValidatorException("No trusted certificate found", null);
    }
}
