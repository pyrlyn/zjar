package java.lang;

public class UnsupportedClassVersionError extends ClassFormatError {
    private static final long serialVersionUID = 1;

    public UnsupportedClassVersionError() {
    }

    public UnsupportedClassVersionError(String s) {
        super(s);
    }
}
