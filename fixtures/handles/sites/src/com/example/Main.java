package com.example;

import java.lang.invoke.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.*;

/** Call sites, switch points, and interfaces made from a handle. */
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

    static MethodType mt(Class<?> r, Class<?>... p) {
        return MethodType.methodType(r, p);
    }

    static class My extends ConstantCallSite {
        int n;
        My(MethodType t, MethodHandle h) throws Throwable {
            super(t, h);
            n = 1;
        }
        MethodHandle early() {
            try {
                System.out.println("early " + getTarget());
            } catch (Throwable e) {
                System.out.println("early ! " + e);
            }
            try {
                System.out.println("early " + dynamicInvoker());
            } catch (Throwable e) {
                System.out.println("early ! " + e);
            }
            System.out.println("early " + type());
            return MethodHandles.constant(int.class, 4);
        }
    }

    static class Mu extends MutableCallSite {
        int sets;
        Mu(MethodType t) {
            super(t);
        }

        @Override public void setTarget(MethodHandle h) {
            sets++;
            super.setTarget(h);
        }
    }

    static class Vo extends VolatileCallSite {
        Vo(MethodType t) {
            super(t);
        }
    }

    static MethodHandle hook(ConstantCallSite c) {
        return ((My) c).early();
    }

    static Object bad(ConstantCallSite c) {
        return "x";
    }

    static MethodHandle none(ConstantCallSite c) {
        return null;
    }

    static MethodHandle other(ConstantCallSite c) {
        return MethodHandles.identity(int.class);
    }

    static MethodHandle fails(ConstantCallSite c) throws Exception {
        throw new java.io.IOException("f");
    }
    public interface Two {
        int a();
        int b();
    }
    public interface Same {
        boolean equals(Object o);
        int a(int x);
        String toString();
    }
    public interface Def {
        int a(int x);
        default int d() {
            return a(1) + 1;
        }
    }

    interface Hid {
        int a(int x);
    }
    public interface Ov {
        int a(int x);
        long a(long x);
    }
    public interface Ov2 extends Def {
        int a(int x);
    }
    public interface Vd {
        void v(String s) throws java.io.IOException;
    }
    public interface Gen<T> {
        T a(T t);
    }

    static int inc(int x) {
        return x + 1;
    }

    static void io(String s) throws java.io.IOException {
        throw new java.io.IOException(s);
    }

    public static void main(String[] args) throws Throwable {
        MethodHandles.Lookup l = MethodHandles.lookup();
        MethodType I = mt(int.class);
        for (String n : new String[] {"hook", "bad", "none", "other", "fails"}) {
            MethodHandle h = l.findStatic(Main.class, n, mt(n.equals("bad") ? Object.class : MethodHandle.class, ConstantCallSite.class));
            t(n, () -> {
                My m = new My(I, h);
                return m.n + " " + m.getTarget() + " " + m.type() + " " + (m.dynamicInvoker() == m.getTarget()) + " " + m.dynamicInvoker().invoke();
            });
        }
        t("nul", () -> new My(null, null));
        t("nul", () -> new My(I, null));
        t("nul", () -> new My(null, l.findStatic(Main.class, "hook", mt(MethodHandle.class, ConstantCallSite.class))));
        t("nul", () -> new MutableCallSite((MethodType) null));
        t("nul", () -> new VolatileCallSite((MethodType) null));
        t("nul", () -> new VolatileCallSite((MethodHandle) null));
        for (CallSite s : new CallSite[] {new Mu(I), new Vo(I), new MutableCallSite(I), new VolatileCallSite(I),
                new MutableCallSite(MethodHandles.constant(int.class, 9))}) {
            String n = s.getClass().getSimpleName();
            t(n, () -> s.getTarget());
            t(n, () -> s.getTarget().invoke());
            t(n, () -> s.type());
            t(n, () -> s.dynamicInvoker());
            t(n, () -> s.dynamicInvoker() == s.dynamicInvoker());
            t(n, () -> s.dynamicInvoker().invoke());
            MethodHandle d = s.dynamicInvoker();
            t(n, () -> {
                s.setTarget(MethodHandles.constant(int.class, 5));
                return d.invoke() + " " + s.getTarget().invoke() + " " + (s instanceof Mu m ? m.sets : -1);
            });
            t(n, () -> {
                s.setTarget(null);
                return 1;
            });
            t(n, () -> {
                s.setTarget(MethodHandles.constant(long.class, 5L));
                return 1;
            });
            t(n, () -> d.invoke());
            t(n, () -> (long) d.invoke());
            t(n, () -> d.invoke(1));
            t(n, () -> d.isVarargsCollector());
            t(n, () -> s.toString().startsWith("java.lang.invoke.") || s.toString().startsWith("Main$"));
        }
        t("va", () -> new ConstantCallSite(l.findStatic(Arrays.class, "asList", mt(List.class, Object[].class))).dynamicInvoker().isVarargsCollector());
        t("va", () -> new MutableCallSite(l.findStatic(Arrays.class, "asList", mt(List.class, Object[].class))).dynamicInvoker().isVarargsCollector());
        t("sync", () -> {
            MutableCallSite.syncAll(null);
            return 1;
        });
        t("sync", () -> {
            MutableCallSite.syncAll(new MutableCallSite[0]);
            return 1;
        });
        t("sync", () -> {
            MutableCallSite.syncAll(new MutableCallSite[] {null});
            return 1;
        });
        SwitchPoint p = new SwitchPoint();
        MethodHandle one = MethodHandles.constant(int.class, 1), two = MethodHandles.constant(int.class, 2);
        MethodHandle g = p.guardWithTest(one, two);
        t("sp", () -> g);
        t("sp", () -> g.invoke());
        t("sp", () -> p.guardWithTest(null, two));
        t("sp", () -> p.guardWithTest(one, null));
        t("sp", () -> p.guardWithTest(one, MethodHandles.constant(long.class, 1L)));
        t("sp", () -> p.guardWithTest(one, MethodHandles.constant(long.class, 1L)).invoke());
        t("sp", () -> {
            SwitchPoint.invalidateAll(null);
            return 1;
        });
        t("sp", () -> {
            SwitchPoint.invalidateAll(new SwitchPoint[] {p, null});
            return 1;
        });
        t("sp", () -> p.hasBeenInvalidated());
        t("sp", () -> {
            SwitchPoint.invalidateAll(new SwitchPoint[] {p, p});
            return p.hasBeenInvalidated();
        });
        t("sp", () -> g.invoke());
        t("sp", () -> p.guardWithTest(one, two));
        t("sp", () -> p.guardWithTest(one, two).invoke());
        t("sp", () -> p.guardWithTest(one, two) == two);
        t("sp", () -> p.guardWithTest(one, MethodHandles.constant(long.class, 1L)).invoke());
        t("sp", () -> {
            SwitchPoint.invalidateAll(new SwitchPoint[0]);
            return 1;
        });
        MethodHandle inc = l.findStatic(Main.class, "inc", mt(int.class, int.class));
        Class<?>[] is = {
            Two.class, Same.class, Def.class, Hid.class, Ov.class, Ov2.class, Vd.class, Gen.class, Runnable.class, IntUnaryOperator.class, Comparator.class,
                    java.io.Serializable.class, String.class, int.class, int[].class, Override.class, Map.class
        };
        for (Class<?> c : is) {
            String n = c.getSimpleName();
            t(n, () -> {
                Object o = MethodHandleProxies.asInterfaceInstance(c, inc);
                return MethodHandleProxies.isWrapperInstance(o) + " " + MethodHandleProxies.wrapperInstanceTarget(o) + " "
                        + (MethodHandleProxies.wrapperInstanceTarget(o) == inc) + " " + MethodHandleProxies.wrapperInstanceType(o) + " " + c.isInstance(o) + " "
                                + Proxy.isProxyClass(o.getClass());
            });
        }
        t("call", () -> MethodHandleProxies.asInterfaceInstance(Def.class, inc).a(4));
        t("call", () -> MethodHandleProxies.asInterfaceInstance(Def.class, inc).d());
        t("call", () -> MethodHandleProxies.asInterfaceInstance(Same.class, inc).a(4));
        t("call", () -> MethodHandleProxies.asInterfaceInstance(Ov.class, inc).a(4) + " " + MethodHandleProxies.asInterfaceInstance(Ov.class,
                MethodHandles.identity(Object.class)).a(4L));
        t("call", () -> MethodHandleProxies.asInterfaceInstance(IntUnaryOperator.class, inc).andThen(x -> x * 2).applyAsInt(3));
        t("call", () -> {
            MethodHandleProxies.asInterfaceInstance(Vd.class, l.findStatic(Main.class, "io", mt(void.class, String.class))).v("z");
            return 1;
        });
        t("call", () -> MethodHandleProxies.asInterfaceInstance(Gen.class, MethodHandles.identity(String.class)).a("s"));
        t("call", () -> MethodHandleProxies.asInterfaceInstance(Gen.class, MethodHandles.identity(String.class)).a(1));
        t("call", () -> {
            MethodHandleProxies.asInterfaceInstance(Runnable.class, MethodHandles.constant(int.class, 1)).run();
            return "ok";
        });
        Def d = MethodHandleProxies.asInterfaceInstance(Def.class, inc), e = MethodHandleProxies.asInterfaceInstance(Def.class, inc);
        t("obj", () -> d.equals(d) + " " + d.equals(e) + " " + d.equals(null) + " " + (d.hashCode() == System.identityHashCode(d)) + " "
                + d.toString().replaceAll("[0-9a-f]{5,}", "H").replace("com.sun.proxy.", ""));
        t("obj", () -> MethodHandleProxies.asInterfaceInstance(Same.class, inc).toString().replaceAll("[0-9a-f]{5,}", "H").replace("com.sun.proxy.", "").replaceAll("\\d+", "N"));
        t("obj", () -> MethodHandleProxies.isWrapperInstance(null));
        t("obj", () -> MethodHandleProxies.wrapperInstanceType(null));
        t("obj", () -> MethodHandleProxies.wrapperInstanceTarget("x"));
        t("obj", () -> MethodHandleProxies.asInterfaceInstance(null, inc));
        t("obj", () -> MethodHandleProxies.asInterfaceInstance(Def.class, null));
        t("obj", () -> MethodHandleProxies.asInterfaceInstance(Runnable.class, MethodHandles.identity(int.class)));
        t("obj", () -> MethodHandleProxies.isWrapperInstance(Proxy.newProxyInstance(Main.class.getClassLoader(), new Class<?>[] {Def.class}, (a, b, c) -> 1)));
        t("obj", () -> MethodHandleProxies.asInterfaceInstance(Comparator.class, inc));
        // Java adds an interface of its own.
        t("obj", () -> d.getClass().getInterfaces()[0]);
    }
}
