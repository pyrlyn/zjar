package java.time.zone;

import java.time.DateTimeException;

public class ZoneRulesException extends DateTimeException {
    private static final long serialVersionUID = 1;

    public ZoneRulesException(String message) {
        super(message);
    }

    public ZoneRulesException(String message, Throwable cause) {
        super(message, cause);
    }
}
