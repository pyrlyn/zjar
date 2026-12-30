package java.lang;

public class VerifyError extends LinkageError {
    private static final long serialVersionUID = 1;

    public VerifyError() {
    }

    public VerifyError(String s) {
        super(s);
    }
}
