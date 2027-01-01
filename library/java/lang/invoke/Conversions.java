package java.lang.invoke;

/**
 * How a handle changes an argument or a result for another type. A value of a
 * primitive type is in an object of exactly its wrapper, and that of void is null.
 */
final class Conversions {
    private static final Class<?>[] TYPES = {boolean.class, byte.class, char.class, short.class, int.class, long.class, float.class, double.class, void.class, Object.class};
    private static final String PRIMITIVES = "byte short int long float double ";

    private Conversions() {
    }

    /** A number below 10 for a primitive type and Object, or else -1. */
    static int place(Class<?> type) {
        for (int i = 0; i < TYPES.length; i++) if (TYPES[i] == type) return i;
        return -1;
    }

    /** Whether each value of a primitive type is one of the other (JLS 5.1.2). */
    static boolean widens(Class<?> from, Class<?> to) {
        if (from == to) return true;
        if (from == boolean.class || to == boolean.class || to == char.class) return false;
        int first = from == char.class ? PRIMITIVES.indexOf("int ") - 1 : PRIMITIVES.indexOf(from.getName() + " ");
        return first < PRIMITIVES.indexOf(to.getName() + " ");
    }

    /** For {@link MethodHandle#asType}, which then says for each value whether it does. */
    static boolean fits(Class<?> from, Class<?> to) {
        if (from == to || from == void.class || to == void.class || to == Object.class) return true;
        if (from == Void.class) return !to.isPrimitive();
        if (from.isPrimitive()) return to.isPrimitive() ? widens(from, to) : to.isAssignableFrom(Boxes.wrapper(from));
        if (!to.isPrimitive()) return true;
        return Boxes.isWrapper(from) ? widens(Boxes.primitive(from), to) : from.isAssignableFrom(Boxes.wrapper(to));
    }

    static boolean fits(MethodType from, MethodType to) {
        int count = from.parameterCount();
        if (count != to.parameterCount() || !fits(to.returnType(), from.returnType())) return false;
        for (int i = 0; i < count; i++) if (!fits(from.parameterType(i), to.parameterType(i))) return false;
        return true;
    }

    /** A value of one type for another that it {@link #fits}. */
    static Object as(Object value, Class<?> from, Class<?> to) {
        if (from == to) return value;
        if (to == void.class) return null;
        if (from == void.class) return Boxes.zero(to);
        if (!to.isPrimitive()) return from.isPrimitive() ? value : to.cast(value);
        if (from.isPrimitive()) return convert(value, to);
        if (value == null) throw new NullPointerException(from == Boxes.wrapper(to)
            ? "Cannot invoke \"" + from.getName() + "." + to + "Value()\" because \"x\" is null"
            : "Cannot invoke \"java.lang.Number." + (to == boolean.class || to == char.class ? "int" : to) + "Value()\" because the return value of \"sun.invoke.util.ValueConversions.primitiveConversion(sun.invoke.util.Wrapper, Object, boolean)\" is null");
        return Boxes.isWrapper(value.getClass()) && widens(Boxes.primitive(value.getClass()), to) ? convert(value, to) : unbox(value, to);
    }

    /** In a new array, since nothing changes one that others know. */
    static Object[] all(Object[] values, MethodType from, MethodType to) {
        Object[] all = new Object[values.length];
        for (int i = 0; i < all.length; i++) all[i] = as(values[i], from.parameterType(i), to.parameterType(i));
        return all;
    }

    /** For {@link MethodHandles#explicitCastArguments}. */
    static Object explicit(Object value, Class<?> from, Class<?> type) {
        if (from == type) return value;
        if (type == void.class) return null;
        if (from == void.class) return Boxes.zero(type);
        if (!type.isPrimitive()) return type.isInterface() ? value : type.cast(value);
        if (value == null) return Boxes.zero(type);
        return Boxes.isWrapper(value.getClass()) ? convert(value, type) : unbox(value, type);
    }

    /** One that is none of the type. */
    private static Object unbox(Object value, Class<?> to) {
        if (!(value instanceof Character) && !(value instanceof Boolean)) value = (Number) value;
        return Boxes.wrapper(to).cast(value);
    }

    /** What {@code MethodHandles.constant} takes for the type. */
    static Object constant(Class<?> type, Object x) {
        if (!type.isPrimitive()) return type.cast(x);
        Class<?> from = x.getClass();
        if (!Boxes.isWrapper(from) || !widens(Boxes.primitive(from), type)) throw new ClassCastException(Boxes.wrapper(type) + " is not compatible with " + from);
        return convert(x, type);
    }

    /** As a cast does (JLS 5.1.3). Of a number, a boolean is its lowest bit. */
    static Object convert(Object value, Class<?> to) {
        if (Boxes.wrapper(to) == value.getClass()) return value;
        Number number = value instanceof Character c ? (Number) (int) c : value instanceof Boolean b ? (Number) (b ? 1 : 0) : (Number) value;
        if (to == boolean.class) return (number.byteValue() & 1) != 0;
        if (to == byte.class) return (byte) number.intValue();
        if (to == short.class) return (short) number.intValue();
        if (to == char.class) return (char) number.intValue();
        if (to == int.class) return number.intValue();
        if (to == long.class) return number.longValue();
        if (to == float.class) return number.floatValue();
        return number.doubleValue();
    }
}
