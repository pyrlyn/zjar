package java.security.cert;

import java.security.GeneralSecurityException;

public class CertPathValidatorException extends GeneralSecurityException {
    private static final long serialVersionUID = -3083180014971893139L;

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
}
