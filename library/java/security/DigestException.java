package java.security;

public class DigestException extends GeneralSecurityException {
    private static final long serialVersionUID = 1;

    public DigestException() {
    }

    public DigestException(String msg) {
        super(msg);
    }

    public DigestException(String msg, Throwable cause) {
        super(msg, cause);
    }

    public DigestException(Throwable cause) {
        super(cause);
    }
}
