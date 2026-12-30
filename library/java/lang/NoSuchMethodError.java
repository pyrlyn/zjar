package java.lang;

public class NoSuchMethodError extends IncompatibleClassChangeError {
    private static final long serialVersionUID = 1;

    public NoSuchMethodError() {
    }

    public NoSuchMethodError(String s) {
        super(s);
    }
}
