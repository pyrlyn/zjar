package java.lang.invoke;

/** A {@link VarHandle} for any place. */
final class Variable extends VarHandle {
    Variable(Class<?> type, Class<?>[] coordinates, Place place, int abilities, boolean isExact) {
        super(type, coordinates, place, abilities, isExact);
    }

    private VarHandle with(boolean isExact) {
        return hasInvokeExactBehavior() == isExact ? this : new Variable(varType(), coordinates(), place, abilities, isExact);
    }

    @Override
    public VarHandle withInvokeExactBehavior() {
        return with(true);
    }

    @Override
    public VarHandle withInvokeBehavior() {
        return with(false);
    }
}
