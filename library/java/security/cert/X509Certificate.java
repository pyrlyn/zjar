package java.security.cert;

import java.math.BigInteger;
import java.security.Principal;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import javax.security.auth.x500.X500Principal;
import sun.security.util.Der;

public abstract class X509Certificate extends Certificate implements X509Extension {
    private static final long serialVersionUID = -2491127588187038216L;

    protected X509Certificate() {
        super("X.509");
    }

    public abstract void checkValidity() throws CertificateExpiredException, CertificateNotYetValidException;

    public abstract void checkValidity(Date date) throws CertificateExpiredException, CertificateNotYetValidException;

    public abstract int getVersion();

    public abstract BigInteger getSerialNumber();

    @Deprecated(since = "16")
    public abstract Principal getIssuerDN();

    // Java reads the certificate of a class that does not have the following ones.

    public X500Principal getIssuerX500Principal() {
        throw Der.stop("a certificate of the program that does not say from whom it is");
    }

    @Deprecated(since = "16")
    public abstract Principal getSubjectDN();

    public X500Principal getSubjectX500Principal() {
        throw Der.stop("a certificate of the program that does not say for whom it is");
    }

    public abstract Date getNotBefore();

    public abstract Date getNotAfter();

    public abstract byte[] getTBSCertificate() throws CertificateEncodingException;

    public abstract byte[] getSignature();

    public abstract String getSigAlgName();

    public abstract String getSigAlgOID();

    public abstract byte[] getSigAlgParams();

    public abstract boolean[] getIssuerUniqueID();

    public abstract boolean[] getSubjectUniqueID();

    public abstract boolean[] getKeyUsage();

    public List<String> getExtendedKeyUsage() throws CertificateParsingException {
        throw Der.stop("a certificate of the program that does not say what its key is for");
    }

    public abstract int getBasicConstraints();

    public Collection<List<?>> getSubjectAlternativeNames() throws CertificateParsingException {
        throw Der.stop("a certificate of the program that does not say its other names");
    }

    public Collection<List<?>> getIssuerAlternativeNames() throws CertificateParsingException {
        throw Der.stop("a certificate of the program that does not say the other names of its issuer");
    }
}
