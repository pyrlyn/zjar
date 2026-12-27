package java.io;

public class CharConversionException extends IOException {
    private static final long serialVersionUID = 1;

    public CharConversionException() {
    }

    public CharConversionException(String s) {
        super(s);
    }
}
