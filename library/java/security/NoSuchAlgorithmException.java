package java.security;

public class NoSuchAlgorithmException extends GeneralSecurityException {
    private static final long serialVersionUID = 1;

    public NoSuchAlgorithmException() {
    }

    public NoSuchAlgorithmException(String msg) {
        super(msg);
    }

    public NoSuchAlgorithmException(String msg, Throwable cause) {
        super(msg, cause);
    }

    public NoSuchAlgorithmException(Throwable cause) {
        super(cause);
    }
}
