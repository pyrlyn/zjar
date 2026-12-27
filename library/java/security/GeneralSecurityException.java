package java.security;

public class GeneralSecurityException extends Exception {
    private static final long serialVersionUID = 1;

    public GeneralSecurityException() {
    }

    public GeneralSecurityException(String msg) {
        super(msg);
    }

    public GeneralSecurityException(String msg, Throwable cause) {
        super(msg, cause);
    }

    public GeneralSecurityException(Throwable cause) {
        super(cause);
    }
}
