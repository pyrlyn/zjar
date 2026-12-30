package java.lang;

public class UnsatisfiedLinkError extends LinkageError {
    private static final long serialVersionUID = 1;

    public UnsatisfiedLinkError() {
    }

    public UnsatisfiedLinkError(String s) {
        super(s);
    }
}
