package java.lang.reflect;

import java.io.Serializable;
import java.util.Objects;

/** src/reflection.zig writes the classes, for the interfaces that a program can give. */
public class Proxy implements Serializable {
    private static final long serialVersionUID = -2222568056686623797L;

    protected InvocationHandler h;

    protected Proxy(InvocationHandler h) {
        this.h = Objects.requireNonNull(h);
    }

    public static Object newProxyInstance(ClassLoader loader, Class<?>[] interfaces, InvocationHandler h) {
        Objects.requireNonNull(h);
        Class<?>[] all = new Class<?>[interfaces.length];
        for (int i = 0; i < all.length; i++) all[i] = interfaces[i];
        for (Class<?> intf : all) if (intf == null) throw new NullPointerException("Cannot invoke \"java.lang.Class.getMethods()\" because \"intf\" is null");
        for (int i = 0; i < all.length; i++) check(loader, all, i);
        Class<?> hidden = null;
        for (Class<?> one : all) {
            if (Modifier.isPublic(one.getModifiers())) continue;
            if (hidden != null && !hidden.getPackageName().equals(one.getPackageName())) throw new IllegalArgumentException("cannot have non-public interfaces in different packages");
            hidden = one;
        }
        return make(all, h);
    }

    private static void check(ClassLoader loader, Class<?>[] all, int at) {
        Class<?> one = all[at];
        boolean isOfJava = loader == null || loader == ClassLoader.getPlatformClassLoader();
        if (isOfJava && one.getClassLoader() != null) throw new IllegalArgumentException(one.getName() + " referenced from a method is not visible from class loader: " + (loader == null ? "null" : "'platform'"));
        if (!one.isInterface()) throw new IllegalArgumentException(one.getName() + " is not an interface");
        if (Members.isSealed(one)) throw new IllegalArgumentException(one.getName() + " is a sealed interface");
        for (int i = 0; i < at; i++) if (all[i] == one) throw new IllegalArgumentException("repeated interface: " + one.getName());
    }

    static Object make(Class<?>[] interfaces, InvocationHandler h) {
        Object made = interfaces.length == 0 ? null : Members.proxy(interfaces[0], interfaces, h);
        if (made != null) return made;
        StringBuilder names = new StringBuilder("a proxy for ").append(interfaces.length == 0 ? "no interface" : "");
        for (int i = 0; i < interfaces.length; i++) names.append(i == 0 ? "" : ", ").append(interfaces[i].getName());
        throw Members.stop(names.append(interfaces.length < 2 ? "" : ", because the program has no such list").toString());
    }

    /** What the classes ask. */
    static boolean same(Class<?>[] given, Class<?>[] have) {
        if (given.length != have.length) return false;
        for (int i = 0; i < have.length; i++) if (given[i] != have[i]) return false;
        return true;
    }

    /** What the classes throw for an exception that the method does not declare. */
    static Throwable undeclared(Throwable thrown, Object proxy) {
        return ((Proxy) proxy).h instanceof Linked.Body ? thrown : new UndeclaredThrowableException(thrown);
    }

    public static boolean isProxyClass(Class<?> cl) {
        if (cl == null) throw new NullPointerException();
        return cl.getSuperclass() == Proxy.class && cl.getSimpleName().startsWith("$Proxy");
    }

    public static InvocationHandler getInvocationHandler(Object proxy) {
        if (!isProxyClass(proxy.getClass())) throw new IllegalArgumentException("not a proxy instance");
        return ((Proxy) proxy).h;
    }
}
