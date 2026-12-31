package java.io;

public class OptionalDataException extends ObjectStreamException {
    private static final long serialVersionUID = -8011121865681257820L;

    public int length;
    public boolean eof;

    OptionalDataException(int length, boolean eof) {
        this.length = length;
        this.eof = eof;
    }
}
