package java.lang.invoke;

/** A place of a call whose target the program chooses. */
public abstract class CallSite {
    private final MethodType type;

    CallSite(MethodType targetType) {
        targetType.basicType();
        type = targetType;
    }

    public MethodType type() {
        return type;
    }

    public abstract MethodHandle getTarget();

    public abstract void setTarget(MethodHandle newTarget);

    public abstract MethodHandle dynamicInvoker();

    final MethodHandle checked(MethodHandle newTarget) {
        if (newTarget.type() != type) throw new WrongMethodTypeException(newTarget + " should be of type " + type);
        return newTarget;
    }

    /** The target of a site that has none yet. */
    static MethodHandle none(MethodType type) {
        return new Adapter(type, args -> {
            throw new IllegalStateException("uninitialized call site");
        });
    }

    /** A handle of what is the target when it is called. */
    final MethodHandle invoker() {
        return new Adapter(type, args -> getTarget().call(args));
    }
}
