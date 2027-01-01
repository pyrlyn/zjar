package java.lang;

import java.io.Serializable;

/** What {@link Class} knows of other classes. src/library.zig calls these methods. */
final class ClassLinks {
    private static final int DECLARING = 0, ENCLOSING = 1, INTERFACES = 2;

    private ClassLinks() {}

    /**
     * The class at this place, or the name of one that the program does not have. The interfaces
     * end with null, and an array has none here.
     */
    private static native Object link(Class<?> of, int place);

    static native int modifiers(Class<?> of);

    static String descriptor(Class<?> of) {
        if (of.isArray()) return of.getName().replace('.', '/');
        if (!of.isPrimitive()) return "L" + of.getName().replace('.', '/') + ";";
        if (of == long.class) return "J";
        return of == boolean.class ? "Z" : of.getName().substring(0, 1).toUpperCase(java.util.Locale.ROOT);
    }

    static Package inPackage(Class<?> of) {
        return Package.of(of);
    }

    static Class<?> declaring(Class<?> of) {
        return found(link(of, DECLARING));
    }

    static Class<?> enclosing(Class<?> of) {
        return found(link(of, ENCLOSING));
    }

    private static Class<?> found(Object link) {
        if (!(link instanceof String)) return (Class<?>) link;
        String name = (String) link;
        NoClassDefFoundError error = new NoClassDefFoundError(name);
        error.initCause(new ClassNotFoundException(name.replace('/', '.')));
        throw error;
    }

    static Class<?>[] interfaces(Class<?> of) {
        if (of.isArray()) return new Class<?>[] {Cloneable.class, Serializable.class};
        int count = 0;
        while (link(of, INTERFACES + count) != null) count++;
        Class<?>[] all = new Class<?>[count];
        for (int i = 0; i < count; i++) all[i] = (Class<?>) link(of, INTERFACES + i);
        return all;
    }

    static boolean isAssignable(Class<?> to, Class<?> from) {
        if (from == null) throw new NullPointerException();
        if (to == from) return true;
        if (to.isPrimitive() || from.isPrimitive()) return false;
        if (to == Object.class) return true;
        if (to.isArray()) return from.isArray() && isAssignable(to.getComponentType(), from.getComponentType());
        if (from.isArray()) return to == Cloneable.class || to == Serializable.class;
        return isAbove(to, from);
    }

    /** Whether {@code from} is a subclass of the other class or implements it. */
    private static boolean isAbove(Class<?> to, Class<?> from) {
        for (Class<?> at = from; at != null; at = at.getSuperclass()) {
            if (at == to) return true;
            if (!to.isInterface()) continue;
            for (int i = INTERFACES; ; i++) {
                Object next = link(at, i);
                if (next == null) break;
                if (isAbove(to, (Class<?>) next)) return true;
            }
        }
        return false;
    }

    static Class<?> asSubclass(Class<?> of, Class<?> clazz) {
        if (clazz.isAssignableFrom(of)) return of;
        throw new ClassCastException(of.toString());
    }
}
