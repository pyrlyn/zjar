package java.security;

/** Its exception is the cause that `Throwable` keeps. */
public class PrivilegedActionException extends Exception {
    private static final long serialVersionUID = 4724086851538908602L;

    public PrivilegedActionException(Exception exception) {
        super(null, exception);
    }

    public Exception getException() {
        return (Exception) super.getCause();
    }

    public String toString() {
        Throwable cause = super.getCause();
        String name = getClass().getName();
        return cause == null ? name : name + ": " + cause;
    }
}
