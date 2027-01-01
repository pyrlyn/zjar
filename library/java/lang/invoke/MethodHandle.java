package java.lang.invoke;

import java.lang.constant.Constable;
import java.lang.constant.MethodHandleDesc;
import java.lang.reflect.Array;
import java.lang.reflect.Linked;
import java.util.List;
import java.util.Optional;

/**
 * Something to call. src/dynamic.zig makes {@link #exact} and {@link #plain} of
 * the calls of {@code invokeExact} and {@code invoke}.
 */
public abstract class MethodHandle implements Constable {
    private static final int MOST = 255;

    private final MethodType type;

    MethodHandle(MethodType type) {
        this.type = type;
    }

    /**
     * Calls it. Each argument is a value of exactly the type of its parameter, as
     * {@link Conversions} has it, and so is the result. The array is the callee's.
     */
    abstract Object call(Object[] args) throws Throwable;

    /** The one of a member that this is, or null. */
    Direct direct() {
        return null;
    }

    final Direct isCrackable() {
        return direct();
    }

    public MethodType type() {
        return type;
    }

    @PolymorphicSignature
    public final native Object invokeExact(Object... args) throws Throwable;

    @PolymorphicSignature
    public final native Object invoke(Object... args) throws Throwable;

    final Object exact(MethodType site, Object[] args) throws Throwable {
        if (site != type) throw new WrongMethodTypeException("expected " + type + " but found " + site);
        return call(args);
    }

    /** As of {@code asType(site)}. */
    Object plain(MethodType site, Object[] args) throws Throwable {
        if (site == type) return call(args);
        checkType(site);
        return converted(site, args);
    }

    final void checkType(MethodType newType) {
        if (!Conversions.fits(newType.basicType(), type)) throw new WrongMethodTypeException("cannot convert " + this + " to " + newType);
    }

    private Object converted(MethodType from, Object[] args) throws Throwable {
        return Conversions.as(call(Conversions.all(args, from, type)), type.returnType(), from.returnType());
    }

    public Object invokeWithArguments(Object... arguments) throws Throwable {
        Object[] args = arguments == null ? new Object[0] : arguments;
        Object[] own = new Object[args.length];
        System.arraycopy(args, 0, own, 0, own.length);
        return plain(MethodType.genericMethodType(own.length), own);
    }

    public Object invokeWithArguments(List<?> arguments) throws Throwable {
        return invokeWithArguments(arguments.toArray());
    }

    public MethodHandle asType(MethodType newType) {
        if (newType == type) return this;
        checkType(newType);
        return new Adapter(newType, args -> converted(newType, args));
    }

    private static Class<?> element(Class<?> arrayType) {
        Class<?> element = arrayType.getComponentType();
        if (element == null) throw new IllegalArgumentException("not an array type: " + arrayType);
        return element;
    }

    public MethodHandle asSpreader(Class<?> arrayType, int arrayLength) {
        return asSpreader(type.parameterCount() - arrayLength, arrayType, arrayLength, false);
    }

    public MethodHandle asSpreader(int pos, Class<?> arrayType, int arrayLength) {
        return asSpreader(pos, arrayType, arrayLength, true);
    }

    private MethodHandle asSpreader(int pos, Class<?> arrayType, int arrayLength, boolean atPosition) {
        Class<?> element = element(arrayType);
        int count = type.parameterCount();
        if (arrayLength < 0 || arrayLength > MOST) throw new IllegalArgumentException("array length is not legal: " + arrayLength);
        if (arrayLength > count) throw new IllegalArgumentException("bad spread array length");
        if (atPosition && (pos < 0 || pos + arrayLength > count)) throw new IllegalArgumentException("bad spread position");
        MethodType spread = type;
        for (int i = 0; i < arrayLength; i++) spread = spread.changeParameterType(pos + i, element);
        MethodHandle target = asType(spread);
        return new Adapter(spread.dropParameterTypes(pos, pos + arrayLength).insertParameterTypes(pos, arrayType), args -> {
            Object array = args[pos];
            if (array == null && arrayLength != 0) throw new NullPointerException("null array reference");
            if (array != null && Array.getLength(array) != arrayLength) throw new IllegalArgumentException("array is not of length " + arrayLength);
            Object[] all = new Object[count];
            System.arraycopy(args, 0, all, 0, pos);
            for (int i = 0; i < arrayLength; i++) all[pos + i] = Array.get(array, i);
            System.arraycopy(args, pos + 1, all, pos + arrayLength, count - pos - arrayLength);
            return target.call(all);
        });
    }

    public MethodHandle withVarargs(boolean makeVarargs) {
        if (makeVarargs == isVarargsCollector()) return this;
        return makeVarargs ? asVarargsCollector(type.lastParameterType()) : asFixedArity();
    }

    /** With the array type for the parameter, which takes such an array. */
    private MethodHandle taking(Class<?> arrayType, int pos) {
        element(arrayType);
        if (!type.parameterType(pos).isAssignableFrom(arrayType)) throw new IllegalArgumentException("array type not assignable to argument: " + this + ", " + arrayType);
        return asFixedArity().asType(type.changeParameterType(pos, arrayType));
    }

    public MethodHandle asCollector(Class<?> arrayType, int arrayLength) {
        return asCollector(type.parameterCount() - 1, arrayType, arrayLength);
    }

    public MethodHandle asCollector(int pos, Class<?> arrayType, int arrayLength) {
        Class<?> element = element(arrayType);
        if (arrayLength < 0 || arrayLength > MOST) throw new IllegalArgumentException("array length is not legal: " + arrayLength);
        if (pos < 0 || pos >= type.parameterCount()) throw new IllegalArgumentException("bad collect position");
        MethodHandle target = taking(arrayType, pos);
        if (arrayLength == MOST) throw new IllegalArgumentException("too many arguments: " + arrayType.getSimpleName() + ", length " + arrayLength);
        Class<?>[] elements = new Class<?>[arrayLength];
        for (int i = 0; i < arrayLength; i++) elements[i] = element;
        return new Adapter(type.dropParameterTypes(pos, pos + 1).insertParameterTypes(pos, elements), args -> target.call(collected(args, pos, element, arrayLength)));
    }

    /** With some of the arguments in an array. */
    static Object[] collected(Object[] args, int pos, Class<?> element, int length) {
        Object[] held = new Object[length];
        System.arraycopy(args, pos, held, 0, length);
        Object array = Linked.array(element, held);
        Object[] all = new Object[args.length - length + 1];
        System.arraycopy(args, 0, all, 0, pos);
        all[pos] = array;
        System.arraycopy(args, pos + length, all, pos + 1, all.length - pos - 1);
        return all;
    }

    public MethodHandle asVarargsCollector(Class<?> arrayType) {
        element(arrayType);
        int last = type.parameterCount() - 1;
        if (last < 0) throw new IllegalArgumentException("array type not assignable to argument: " + this + ", " + arrayType);
        if (isVarargsCollector() && type.parameterType(last) == arrayType) return this;
        return new Collector(taking(arrayType, last));
    }

    public boolean isVarargsCollector() {
        return false;
    }

    public MethodHandle asFixedArity() {
        return this;
    }

    public MethodHandle bindTo(Object x) {
        if (type.parameterCount() == 0 || type.parameterType(0).isPrimitive()) throw new IllegalArgumentException("no leading reference parameter");
        return MethodHandles.insertArguments(this, 0, type.parameterType(0).cast(x));
    }

    @Override
    public Optional<MethodHandleDesc> describeConstable() {
        return Optional.empty();
    }

    @Override
    public String toString() {
        return "MethodHandle" + type;
    }

    /** As the ones of Java, whose callers have a type of their own. */
    @java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
    @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
    @interface PolymorphicSignature {
    }
}
