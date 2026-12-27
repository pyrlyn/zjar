package java.lang;

public class AbstractMethodError extends IncompatibleClassChangeError {
    private static final long serialVersionUID = 1;

    public AbstractMethodError() {
    }

    public AbstractMethodError(String s) {
        super(s);
    }
}
