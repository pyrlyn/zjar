package java.lang;

public class IllegalAccessError extends IncompatibleClassChangeError {
    private static final long serialVersionUID = 1;

    public IllegalAccessError() {
    }

    public IllegalAccessError(String s) {
        super(s);
    }
}
