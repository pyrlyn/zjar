package java.util.zip;

public class ZipError extends InternalError {
    private static final long serialVersionUID = 1;

    public ZipError(String s) {
        super(s);
    }
}
