package sun.security.validator;

import java.security.cert.CertificateException;

public class ValidatorException extends CertificateException {
    private static final long serialVersionUID = -2836879718282292155L;

    public ValidatorException(String msg, Throwable cause) {
        super(msg, cause);
    }
}
