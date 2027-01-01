package java.lang.reflect;

import java.util.concurrent.ConcurrentHashMap;

/** The classes of methods on the stack, for {@link StackWalker}. */
public final class Callers {
    private static final ConcurrentHashMap<String, Class<?>> known = new ConcurrentHashMap<>();

    private Callers() {}

    public static Class<?> classOf(StackTraceElement method) {
        String name = method.getClassName();
        Class<?> found = known.get(name);
        if (found != null) return found;
        found = Names.declaring(name);
        if (found == null) throw Members.stop("the class " + name + " of a method on the stack");
        known.put(name, found);
        return found;
    }
}
