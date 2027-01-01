package com.example;

import java.lang.reflect.*;
import java.util.*;
import java.util.function.*;

/** Default methods of interfaces of a proxy. */
public class Main {
    interface A {
        Object r() throws Throwable;
    }

    static void t(String n, A a) {
        try {
            Object o = a.r();
            System.out.println(n + " " + o);
        } catch (Throwable x) {
            System.out.println(n + " ! " + x + " / " + x.getCause());
        }
    }
    public interface D {
        int a(int x);
        default int d() {
            return a(1) + 1;
        }
        default String s(String p, long l, int... v) {
            return p + l + v.length;
        }
        default void boom() throws java.io.IOException {
            throw new java.io.IOException("b");
        }
        default int npe(Object o) {
            return o.hashCode();
        }

        static int st() {
            return 1;
        }
    }
    public interface E extends D {
        default int d() {
            return 100;
        }
        int a(int x);
    }
    public interface F extends D {
        int d();
    }
    public interface G {
        default int d() {
            return 7;
        }
    }
    public interface H extends D {
    }

    interface Hid {
        default int h() {
            return 5;
        }
    }
    public interface I2 extends E, H {
    }
    public interface J extends G {
        default int d() {
            return G.super.d() + 1;
        }
    }
    @SuppressWarnings("unchecked") static <T> T p(InvocationHandler h, Class<?>... c) {
        return (T) Proxy.newProxyInstance(Main.class.getClassLoader(), c, h);
    }

    static Method m(Class<?> c, String n) {
        for (Method m : c.getDeclaredMethods()) if (m.getName().equals(n)) return m;
        return null;
    }

    static Object call(Object p, Method m, Object... a) throws Throwable {
        return InvocationHandler.invokeDefault(p, m, a);
    }

    public static void main(String[] args) throws Throwable {
        Hidden.main(args);
        InvocationHandler h = (x, m, a) -> m.isDefault() ? InvocationHandler.invokeDefault(x, m, a) : m.getName().equals("a") ? (int) a[0] * 10 : m.getName();
        D d = p(h, D.class);
        t("d", () -> d.d());
        t("s", () -> d.s("p", 3L, 1, 2));
        t("boom", () -> {
            d.boom();
            return 1;
        });
        t("npe", () -> d.npe(null));
        t("npe", () -> d.npe("x"));
        t("a", () -> d.a(3));
        E e = p(h, E.class);
        t("e", () -> e.d());
        G g = p(h, G.class);
        t("g", () -> g.d());
        J j = p(h, J.class);
        t("j", () -> j.d());
        H hh = p(h, H.class);
        t("h", () -> hh.d());
        I2 i2 = p(h, I2.class);
        t("i2", () -> i2.d());
        Hid hid = p(h, Hid.class);
        t("hid", () -> hid.h());
        F f = p(h, F.class);
        t("f", () -> f.d());
        Object two = p(h, D.class, G.class), owt = p(h, G.class, D.class);
        t("two", () -> ((D) two).d());
        t("two", () -> ((G) two).d());
        t("owt", () -> ((D) owt).d());
        t("owt", () -> call(owt, m(D.class, "d")));
        t("x", () -> call(null, m(D.class, "d")));
        t("x", () -> call("s", m(D.class, "d")));
        t("x", () -> call(d, null));
        t("x", () -> call(d, m(D.class, "a"), 1));
        t("x", () -> call(d, m(D.class, "st")));
        t("x", () -> call(d, Object.class.getMethod("hashCode")));
        t("x", () -> call(d, m(G.class, "d")));
        t("x", () -> call(d, m(E.class, "d")));
        t("x", () -> call(e, m(D.class, "d")));
        t("x", () -> call(hh, m(D.class, "d")));
        t("x", () -> call(i2, m(D.class, "d")));
        t("x", () -> call(i2, m(E.class, "d")));
        t("x", () -> call(j, m(G.class, "d")));
        t("x", () -> call(f, m(D.class, "d")));
        t("y", () -> call(d, m(D.class, "d"), (Object[]) null));
        t("y", () -> call(d, m(D.class, "d"), 1));
        t("y", () -> call(d, m(D.class, "s"), "a", 1L, new int[2]));
        t("y", () -> call(d, m(D.class, "s"), "a", 1, new int[2]));
        t("y", () -> call(d, m(D.class, "s"), "a", "b", new int[2]));
        t("y", () -> call(d, m(D.class, "s"), "a", 1L));
        t("y", () -> call(d, m(D.class, "s"), "a", null, null));
        t("y", () -> call(d, m(D.class, "s"), (Object[]) null));
        t("y", () -> call(d, m(D.class, "s"), 1, 1L, null));
        t("y", () -> call(d, m(D.class, "npe"), new Object[] {null}));
        t("y", () -> call(d, m(D.class, "boom")));
        Comparator<String> c = p((x, m, a) -> m.isDefault() ? InvocationHandler.invokeDefault(x, m, a) : ((String) a[0]).compareTo((String) a[1]), Comparator.class);
        t("c", () -> c.reversed().compare("a", "b"));
        t("c", () -> c.thenComparing(Comparator.naturalOrder()).compare("a", "b"));
        Function<Integer, Integer> fn = p((x, m, a) -> m.isDefault() ? InvocationHandler.invokeDefault(x, m, a) : (Integer) a[0] + 1, Function.class);
        t("fn", () -> fn.andThen(fn).apply(1));
        t("fn", () -> fn.compose(fn).andThen(fn).apply(1));
    }
}
