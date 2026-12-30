package java.util;

public class MissingResourceException extends RuntimeException {
    private static final long serialVersionUID = 1;

    private final String className;
    private final String key;

    public MissingResourceException(String s, String className, String key) {
        super(s);
        this.className = className;
        this.key = key;
    }

    MissingResourceException(String s, String className, String key, Throwable cause) {
        this(s, className, key);
        if (cause != null) initCause(cause);
    }

    public String getClassName() {
        return className;
    }

    public String getKey() {
        return key;
    }
}
