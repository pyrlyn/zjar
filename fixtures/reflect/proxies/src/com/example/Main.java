package com.example;

import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.lang.reflect.UndeclaredThrowableException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/** Proxies for interfaces of the program and of Java. */
public class Main {
    public interface Shapes {
        int count(int a, long b, String c) throws IOException;

        double all(byte a, short b, char c, boolean d, float e, double f, int[] g, String[][] h);

        default String name() {
            return "default";
        }

        static String none() {
            return "static";
        }

        void nothing();
    }

    interface Hidden extends Shapes {
        long wide();

        Object name(Object of);
    }

    interface Narrow extends Supplier<String> {
        String get();
    }

    interface Any {
        void any() throws Throwable;
    }

    static class Real implements Shapes, Comparable<Real> {
        public int count(int a, long b, String c) throws IOException {
            if (c == null) throw new IOException("no text");
            return a + (int) b + c.length();
        }

        public double all(byte a, short b, char c, boolean d, float e, double f, int[] g, String[][] h) {
            return a + b + c + e + f + g.length + h.length;
        }

        public void nothing() {
            System.out.println("nothing");
        }

        public int compareTo(Real other) {
            return 7;
        }
    }

    interface Code {
        Object run() throws Throwable;
    }

    static void show(String what, Code code) {
        try {
            System.out.println(what + ": " + code.run());
        } catch (Throwable t) {
            System.out.println(what + ": " + t + (t.getCause() == null ? "" : " from " + t.getCause()));
        }
    }

    static Object proxy(InvocationHandler handler, Class<?>... of) {
        return Proxy.newProxyInstance(Main.class.getClassLoader(), of, handler);
    }

    /** Gives each call to an object and says so. */
    static class Logging implements InvocationHandler {
        private final Real real;

        Logging(Real real) {
            this.real = real;
        }

        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            System.out.println("  " + method + " " + Arrays.deepToString(args));
            try {
                return method.invoke(real, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }

    public static void main(String[] args) throws Exception {
        Shapes shapes = (Shapes) proxy(new Logging(new Real()), Shapes.class);
        show("count", () -> shapes.count(1, 2, "three"));
        show("declared", () -> shapes.count(1, 2, null));
        show("all", () -> shapes.all((byte) 1, (short) 2, 'c', true, 1.5f, 2.5, new int[3], new String[][] {{"a"}, null}));
        show("name", shapes::name);
        shapes.nothing();
        System.out.println(Shapes.none());

        InvocationHandler tell = (proxy, method, given) -> method.getName().equals("toString") ? "told" : method.getName().equals("hashCode") ? 5 : method.getName().equals("equals") ? proxy == given[0] : null;
        Hidden hidden = (Hidden) proxy(tell, Hidden.class);
        System.out.println(hidden + " " + hidden.hashCode() + " " + hidden.equals(hidden) + " " + hidden.equals("x") + " " + hidden.name("y") + " " + hidden.name());
        show("null", hidden::wide);
        System.out.println(hidden instanceof Shapes);

        show("wrong", () -> ((Shapes) proxy((p, m, a) -> "text", Shapes.class)).count(1, 2, ""));
        show("short", () -> ((Shapes) proxy((p, m, a) -> (short) 1, Shapes.class)).count(1, 2, ""));
        show("wrong name", () -> ((Shapes) proxy((p, m, a) -> 1, Shapes.class)).name());
        show("undeclared", () -> {
            ((Shapes) proxy((p, m, a) -> { throw new TimeoutException("late"); }, Shapes.class)).nothing();
            return null;
        });
        show("runtime", () -> ((Shapes) proxy((p, m, a) -> { throw new IllegalStateException("no"); }, Shapes.class)).name());
        show("error", () -> ((Shapes) proxy((p, m, a) -> { throw new AssertionError("bad"); }, Shapes.class)).name());
        show("any", () -> {
            ((Any) proxy((p, m, a) -> { throw new TimeoutException("any"); }, Any.class)).any();
            return null;
        });
        try {
            ((Runnable) proxy((p, m, a) -> { throw new TimeoutException("run"); }, Runnable.class)).run();
        } catch (UndeclaredThrowableException e) {
            System.out.println(e.getUndeclaredThrowable() + " " + e.getMessage());
        }

        // Of Java, with a list, and with the list of a class.
        @SuppressWarnings("unchecked")
        Comparator<String> order = (Comparator<String>) proxy((p, m, a) -> ((String) a[1]).compareTo((String) a[0]), Comparator.class);
        List<String> words = new ArrayList<>(List.of("b", "c", "a"));
        words.sort(order);
        System.out.println(words);
        Narrow narrow = (Narrow) proxy((p, m, a) -> m.getReturnType().getName(), Narrow.class);
        System.out.println(narrow.get() + " " + ((Supplier<?>) narrow).get());
        Object both = proxy((p, m, a) -> m.getDeclaringClass().getName(), Any.class, Supplier.class);
        System.out.println(((Supplier<?>) both).get() + " " + (both instanceof Any) + " " + (both instanceof Runnable));
        Object own = Proxy.newProxyInstance(Main.class.getClassLoader(), Real.class.getInterfaces(), new Logging(new Real()));
        System.out.println(((Shapes) own).count(4, 5, "") + " " + Arrays.toString(own.getClass().getInterfaces()));

        Class<?> type = shapes.getClass();
        System.out.println(Proxy.isProxyClass(type) + " " + Proxy.isProxyClass(Proxy.class) + " " + Proxy.isProxyClass(Real.class) + " " + type.getSuperclass() + " " + Modifier.toString(type.getModifiers()) + " " + type.isSynthetic() + " " + Modifier.toString(hidden.getClass().getModifiers()) + " " + hidden.getClass().getPackageName());
        System.out.println(type.getName().startsWith("jdk.proxy") + " " + type.getSimpleName().startsWith("$Proxy") + " " + (type == proxy(tell, Shapes.class).getClass()) + " " + (Proxy.getInvocationHandler(hidden) == tell));

        show("no handler", () -> proxy(null, Shapes.class));
        show("no list", () -> proxy(tell, (Class<?>[]) null));
        show("no class", () -> proxy(tell, Shapes.class, null));
        show("class", () -> proxy(tell, Real.class));
        show("array", () -> proxy(tell, int[].class));
        show("twice", () -> proxy(tell, Shapes.class, Any.class, Shapes.class));
        show("loader", () -> Proxy.newProxyInstance(null, new Class<?>[] {Shapes.class}, tell));
        show("platform", () -> Proxy.newProxyInstance(ClassLoader.getPlatformClassLoader(), new Class<?>[] {Shapes.class}, tell));
        show("no proxy", () -> Proxy.getInvocationHandler("text"));
        show("null class", () -> Proxy.isProxyClass(null));
    }
}
