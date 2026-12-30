package java.lang;

public class ClassFormatError extends LinkageError {
    private static final long serialVersionUID = 1;

    public ClassFormatError() {
    }

    public ClassFormatError(String s) {
        super(s);
    }
}
