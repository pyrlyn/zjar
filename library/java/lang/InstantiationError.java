package java.lang;

public class InstantiationError extends IncompatibleClassChangeError {
    private static final long serialVersionUID = 1;

    public InstantiationError() {
    }

    public InstantiationError(String s) {
        super(s);
    }
}
