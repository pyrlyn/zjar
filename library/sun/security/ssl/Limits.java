package sun.security.ssl;

import java.security.PublicKey;
import java.security.cert.CertPathValidatorException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECKey;
import java.security.interfaces.RSAKey;
import java.util.Arrays;

/** What Java does not take even if a trust manager of the program does. */
final class Limits {
    private Limits() {}

    /** Null if there is none. */
    static CertificateException problem(X509Certificate[] chain, X509Certificate[] accepted) {
        int last = chain.length - 1;
        if (accepted != null && Arrays.asList(accepted).contains(chain[last])) last--;
        try {
            for (int i = last; i >= 0; i--) check(chain[i]);
            return null;
        } catch (CertPathValidatorException e) {
            return new CertificateException("Certificates do not conform to algorithm constraints", e);
        }
    }

    private static void check(X509Certificate one) throws CertPathValidatorException {
        String algorithm = one.getSigAlgName();
        if (algorithm.startsWith("MD2") || algorithm.startsWith("MD5")) throw new CertPathValidatorException("Algorithm constraints check failed on signature algorithm: " + algorithm);
        PublicKey key = one.getPublicKey();
        int size = key instanceof RSAKey rsa ? rsa.getModulus().bitLength() : key instanceof ECKey ec ? ec.getParams().getOrder().bitLength() : 0;
        int least = key instanceof RSAKey ? 1024 : 224;
        if (size > 0 && size < least) throw new CertPathValidatorException("Algorithm constraints check failed on keysize limits: " + key.getAlgorithm() + " " + size + " bit key used with certificate: " + one.getSubjectX500Principal());
    }
}
