package java.lang.invoke;

public class ConstantCallSite extends CallSite {
    private final MethodHandle target;

    public ConstantCallSite(MethodHandle target) {
        super(target.type());
        this.target = target;
    }

    protected ConstantCallSite(MethodType targetType, MethodHandle createTargetHook) throws Throwable {
        super(targetType);
        MethodHandle newTarget = (MethodHandle) createTargetHook.invokeWithArguments(this);
        target = checked(newTarget);
    }

    @Override
    public final MethodHandle getTarget() {
        // Null while the hook runs.
        if (target == null) throw new IllegalStateException();
        return target;
    }

    @Override
    public final void setTarget(MethodHandle ignore) {
        throw new UnsupportedOperationException();
    }

    @Override
    public final MethodHandle dynamicInvoker() {
        return getTarget();
    }
}
