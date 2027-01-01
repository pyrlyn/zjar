package java.lang.invoke;

/** The classes of the objects that hold values of primitive types. */
final class Boxes {
    private static final Class<?>[] PRIMITIVES = {boolean.class, byte.class, short.class, char.class, int.class, long.class, float.class, double.class, void.class};
    private static final Class<?>[] WRAPPERS = {Boolean.class, Byte.class, Short.class, Character.class, Integer.class, Long.class, Float.class, Double.class, Void.class};

    private Boxes() {
    }

    /** The type itself if it is none of them. */
    static Class<?> wrapper(Class<?> type) {
        return other(type, PRIMITIVES, WRAPPERS);
    }

    static Class<?> primitive(Class<?> type) {
        return other(type, WRAPPERS, PRIMITIVES);
    }

    private static Class<?> other(Class<?> type, Class<?>[] from, Class<?>[] to) {
        for (int i = 0; i < from.length; i++) if (from[i] == type) return to[i];
        return type;
    }

    static boolean isWrapper(Class<?> type) {
        return primitive(type) != type;
    }

    /** As the values of a field that nobody wrote. Null for void and classes. */
    static Object zero(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == char.class) return (char) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0f;
        if (type == double.class) return 0d;
        return null;
    }
}
