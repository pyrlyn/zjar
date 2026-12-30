package java.lang.reflect;

/** Its target is the cause that `Throwable` keeps. */
public class InvocationTargetException extends ReflectiveOperationException {
    private static final long serialVersionUID = 4085088731926701167L;

    protected InvocationTargetException() {
        super((Throwable) null);
    }

    public InvocationTargetException(Throwable target) {
        super(null, target);
    }

    public InvocationTargetException(Throwable target, String s) {
        super(s, target);
    }

    public Throwable getTargetException() {
        return super.getCause();
    }

    public Throwable getCause() {
        return super.getCause();
    }
}
