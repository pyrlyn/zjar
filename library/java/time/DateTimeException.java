package java.time;

public class DateTimeException extends RuntimeException {
    private static final long serialVersionUID = 1;

    public DateTimeException(String message) {
        super(message);
    }

    public DateTimeException(String message, Throwable cause) {
        super(message, cause);
    }
}
