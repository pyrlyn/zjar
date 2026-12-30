package java.lang;

public class NoSuchMethodException extends ReflectiveOperationException {
    private static final long serialVersionUID = 1;

    public NoSuchMethodException() {
    }

    public NoSuchMethodException(String s) {
        super(s);
    }
}
