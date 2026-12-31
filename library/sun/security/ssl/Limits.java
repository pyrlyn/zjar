package sun.security.ssl;

import java.security.cert.CertPathValidatorException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Arrays;

/** What Java does not take even if a trust manager of the program does. */
final class Limits {
    private Limits() {}

    /** Null if there is none. */
    static CertificateException problem(X509Certificate[] chain, X509Certificate[] accepted) {
        int last = chain.length - 1;
        if (accepted != null && Arrays.asList(accepted).contains(chain[last])) last--;
        try {
            // The program can have changed the array.
            for (int i = last; i >= 0; i--) if (chain[i] != null) sun.security.x509.Limits.check(chain[i]);
            return null;
        } catch (CertPathValidatorException e) {
            return new CertificateException("Certificates do not conform to algorithm constraints", e);
        }
    }
}
