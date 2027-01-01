package java.lang.invoke;

import java.util.Objects;

public class MutableCallSite extends CallSite {
    private MethodHandle target;

    public MutableCallSite(MethodType type) {
        super(type);
        target = none(type);
    }

    public MutableCallSite(MethodHandle target) {
        super(target.type());
        this.target = target;
    }

    @Override
    public final MethodHandle getTarget() {
        return target;
    }

    @Override
    public void setTarget(MethodHandle newTarget) {
        target = checked(newTarget);
    }

    @Override
    public final MethodHandle dynamicInvoker() {
        return invoker();
    }

    /** The threads of zjar see a new target at once. */
    public static void syncAll(MutableCallSite[] sites) {
        for (int i = 0; i < sites.length; i++) Objects.requireNonNull(sites[i]);
    }
}
