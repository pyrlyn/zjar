package java.lang;

public class IllegalCallerException extends RuntimeException {
    private static final long serialVersionUID = 1;

    public IllegalCallerException() {
    }

    public IllegalCallerException(String s) {
        super(s);
    }

    public IllegalCallerException(String s, Throwable cause) {
        super(s, cause);
    }

    public IllegalCallerException(Throwable cause) {
        super(cause);
    }
}
