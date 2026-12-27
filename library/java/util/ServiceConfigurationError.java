package java.util;

public class ServiceConfigurationError extends Error {
    private static final long serialVersionUID = 1;

    public ServiceConfigurationError(String msg) {
        super(msg);
    }

    public ServiceConfigurationError(String msg, Throwable cause) {
        super(msg, cause);
    }
}
