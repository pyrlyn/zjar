package java.security.cert;

import java.security.GeneralSecurityException;

public class CertPathValidatorException extends GeneralSecurityException {
    private static final long serialVersionUID = -3083180014971893139L;

    /** Of a kind of problem. */
    public interface Reason extends java.io.Serializable {}

    public enum BasicReason implements Reason {
        UNSPECIFIED, EXPIRED, NOT_YET_VALID, REVOKED, UNDETERMINED_REVOCATION_STATUS, INVALID_SIGNATURE, ALGORITHM_CONSTRAINED
    }

    private Reason reason = BasicReason.UNSPECIFIED;

    public CertPathValidatorException() {}

    public CertPathValidatorException(String msg) {
        super(msg);
    }

    public CertPathValidatorException(Throwable cause) {
        super(cause);
    }

    public CertPathValidatorException(String msg, Throwable cause) {
        super(msg, cause);
    }

    /** Nobody can ask for the path and the index. */
    public CertPathValidatorException(String msg, Throwable cause, CertPath certPath, int index, Reason reason) {
        super(msg, cause);
        if (certPath == null && index != -1) throw new IllegalArgumentException();
        if (index < -1 || certPath != null && index >= certPath.getCertificates().size()) throw new IndexOutOfBoundsException();
        if (reason == null) throw new NullPointerException("reason can't be null");
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
