package java.lang.invoke;

/** A handle whose last arguments can come one by one. */
final class Collector extends MethodHandle {
    private final MethodHandle target;

    Collector(MethodHandle target) {
        super(target.type());
        this.target = target;
    }

    @Override
    Object call(Object[] args) throws Throwable {
        return target.call(args);
    }

    @Override
    Object plain(MethodType site, Object[] args) throws Throwable {
        return asType(site).call(args);
    }

    /** There can be more of them than a type can have. */
    @Override
    public Object invokeWithArguments(Object... arguments) throws Throwable {
        int last = type().parameterCount() - 1;
        if (arguments == null || arguments.length < last) return target.invokeWithArguments(arguments);
        Class<?> element = type().parameterType(last).getComponentType();
        Object[] args = new Object[arguments.length];
        for (int i = 0; i < args.length; i++) args[i] = Conversions.as(arguments[i], Object.class, i < last ? type().parameterType(i) : element);
        return target.call(collected(args, last, element, args.length - last));
    }

    @Override
    public MethodHandle asType(MethodType newType) {
        if (newType == type()) return this;
        int last = type().parameterCount() - 1;
        int count = newType.basicType().parameterCount();
        Class<?> array = type().parameterType(last);
        if (count < last || count == last + 1 && array.isAssignableFrom(newType.parameterType(last))) return target.asType(newType);
        return target.asCollector(array, count - last).asType(newType);
    }

    @Override
    Direct direct() {
        return target.direct();
    }

    @Override
    public boolean isVarargsCollector() {
        return true;
    }

    @Override
    public MethodHandle asFixedArity() {
        return target;
    }
}
