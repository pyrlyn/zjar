package java.lang.invoke;

/** Handles of what other library classes put into theirs. Java has no such class. */
public final class Parts {
    /** Gets one argument for each parameter of the type. */
    public interface Body {
        Object run(Object[] args);
    }

    private Parts() {
    }

    public static MethodHandle of(Body body, Class<?> result, Class<?>... parameters) {
        return new Adapter(MethodType.methodType(result, parameters), body::run);
    }
}
