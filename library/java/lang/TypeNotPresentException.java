package java.lang;

public class TypeNotPresentException extends RuntimeException {
    private static final long serialVersionUID = 1;

    private final String typeName;

    public TypeNotPresentException(String typeName, Throwable cause) {
        super("Type " + typeName + " not present", cause);
        this.typeName = typeName;
    }

    public String typeName() {
        return typeName;
    }
}
