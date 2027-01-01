package sun.security.x509;

import java.security.PublicKey;
import java.security.cert.CertPathValidatorException;
import java.security.cert.PKIXReason;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECKey;
import java.security.interfaces.RSAKey;

/** Which algorithms and keys are too weak. */
public final class Limits {
    private Limits() {}

    public static void check(X509Certificate one) throws CertPathValidatorException {
        String algorithm = one.getSigAlgName();
        if (algorithm.startsWith("MD2") || algorithm.startsWith("MD5")) throw problem("signature algorithm: " + algorithm);
        boolean[] usage = one.getKeyUsage();
        // The last two only say more about another one.
        boolean isUsed = usage == null;
        for (int i = 0; !isUsed && i < usage.length && i < 7; i++) isUsed = usage[i];
        if (!isUsed) throw Paths.problem("incorrect KeyUsage extension bits", PKIXReason.INVALID_KEY_USAGE);
        PublicKey key = one.getPublicKey();
        if (isWeak(key)) throw problem("keysize limits: " + key.getAlgorithm() + " " + size(key) + " bit key used with certificate: " + one.getSubjectX500Principal());
    }

    /** Whether what the first one signs is strong enough. */
    static void checkKey(X509Certificate by, X509Certificate one) throws CertPathValidatorException {
        if (!isWeak(by.getPublicKey())) return;
        try {
            check(one);
        } catch (CertPathValidatorException e) {
            // Its own problem comes first.
            return;
        }
        CertPathValidatorException e = problem("signature algorithm: " + one.getSigAlgName());
        throw Paths.problem(e.getMessage(), e, e.getReason());
    }

    private static CertPathValidatorException problem(String what) {
        return Paths.problem("Algorithm constraints check failed on " + what, CertPathValidatorException.BasicReason.ALGORITHM_CONSTRAINED);
    }

    private static int size(PublicKey key) {
        return key instanceof RSAKey rsa ? rsa.getModulus().bitLength() : key instanceof ECKey ec ? ec.getParams().getOrder().bitLength() : 0;
    }

    /** For the certificate of a client. */
    public static boolean isWeak(X509Certificate one) {
        String algorithm = one.getSigAlgName();
        return algorithm.startsWith("MD2") || algorithm.startsWith("MD5") || isWeak(one.getPublicKey());
    }

    private static boolean isWeak(PublicKey key) {
        int size = size(key);
        return size > 0 && size < (key instanceof RSAKey ? 1024 : 224);
    }
}
