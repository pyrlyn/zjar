package com.example;

import java.lang.invoke.*;
import java.lang.reflect.*;
import java.util.*;

/** Private methods, protected ones and those of interfaces. */
public class Kinds {
    static MethodType mt(Class<?> r, Class<?>... p) {
        return MethodType.methodType(r, p);
    }

    interface Act {
        Object run() throws Throwable;
    }

    static void t(String n, Act c) {
        String s;
        try {
            Object o = c.run();
            s = n + " " + (o instanceof MethodHandle h ? "" + h.type() + h.isVarargsCollector() : o);
        } catch (Throwable e) {
            s = n + " ! " + e + (e.getCause() != null ? " / " + e.getCause() : "");
        }
        System.out.println(s.replaceAll("@[0-9a-f]+", "@"));
    }

    interface I {
        int abs();
        default int def() {
            return 1;
        }
        private int pr() {
            return 3;
        }

        static int st() {
            return 1;
        }
    }

    static abstract class B implements I {
        int x;
        abstract int none();
    }

    static abstract class B2 extends B {
    }

    static class C extends B2 {
        public int abs() {
            return 22;
        }
        int none() {
            return 5;
        }
        int spec() throws Throwable {
            return 1;
        }

        static MethodHandles.Lookup l() {
            return MethodHandles.lookup();
        }
    }

    public static void main(String[] x) throws Throwable {
        MethodHandles.Lookup l = MethodHandles.lookup(), lc = C.l(), pub = MethodHandles.publicLookup();
        C c = new C();
        t("ras", () -> l.revealDirect(l.findVirtual(C.class, "def", mt(int.class))).reflectAs(Method.class, l));
        t("ras", () -> l.revealDirect(l.findVirtual(B.class, "abs", mt(int.class))).reflectAs(Method.class, l));
        t("ras", () -> l.revealDirect(l.findVirtual(I.class, "hashCode", mt(int.class))).reflectAs(Method.class, l));
        t("ras", () -> MethodHandles.reflectAs(Method.class, l.findVirtual(C.class, "def", mt(int.class))));
        t("b2", () -> l.revealDirect(l.findVirtual(B2.class, "abs", mt(int.class))));
        t("b2", () -> l.revealDirect(l.findVirtual(B2.class, "def", mt(int.class))));
        t("b2", () -> l.revealDirect(l.findVirtual(B2.class, "none", mt(int.class))));
        t("ame", () -> lc.findSpecial(B.class, "abs", mt(int.class), C.class).invoke(c));
        t("ame", () -> lc.revealDirect(lc.findSpecial(B.class, "abs", mt(int.class), C.class)));
        t("ame", () -> lc.revealDirect(lc.findSpecial(B.class, "def", mt(int.class), C.class)));
        t("ame", () -> lc.findSpecial(B.class, "def", mt(int.class), C.class).invoke(c));
        t("ame", () -> lc.unreflectSpecial(I.class.getDeclaredMethod("abs"), C.class));
        t("ame", () -> lc.unreflectSpecial(B.class.getDeclaredMethod("none"), C.class));
        t("pl", () -> {
            MethodHandles.Lookup k = MethodHandles.privateLookupIn(Kinds.class, l);
            return k + " " + k.lookupModes() + (k == l);
        });
        t("pl", () -> {
            MethodHandles.Lookup k = MethodHandles.privateLookupIn(Runnable.class, pub);
            return k;
        });
        for (Class<?> k : new Class<?>[] {StringBuilder.class.getSuperclass(), StringBuilder.class,
                C.class}) for (MethodHandles.Lookup m : new MethodHandles.Lookup[] {l, pub, l.in(String.class), l.dropLookupMode(1), l.dropLookupMode(16),
                        l.dropLookupMode(1).in(String.class)}) t("in", () -> m + " " + m.in(k) + " " + m.in(k).lookupModes() + " " + m.in(k).previousLookupClass());
        t("nul", () -> l.findSpecial(Object.class, "toString", mt(String.class), null));
        t("nul", () -> pub.findSpecial(Object.class, "toString", mt(String.class), null));
        t("nul", () -> l.findStatic(C.class, null, null));
        t("nul", () -> l.bind(null, null, null));
        t("nul", () -> l.findVirtual(C.class, "<x", null));
        t("set", () -> l.findSetter(C.class, "no", int.class));
        t("set", () -> l.findStaticSetter(C.class, "no", int.class));
        t("set", () -> l.findStaticGetter(C.class, "no", int.class));
        t("set", () -> l.findStaticVarHandle(C.class, "no", int.class));
        t("set", () -> l.revealDirect(l.findGetter(C.class, "x", int.class)));
        t("set", () -> l.findGetter(C.class, "x", int.class).type());
        t("set", () -> l.revealDirect(l.findSetter(C.class, "x", int.class)).reflectAs(Field.class, l));
        t("prim", () -> l.findVirtual(int.class, "hashCode", mt(int.class)));
        t("prim", () -> l.findGetter(int.class, "x", int.class));
        t("prim", () -> l.dropLookupMode(1).accessClass(int.class));
        t("arr", () -> l.findVirtual(int[].class, "clone", mt(Object.class)).invoke((int[]) null));
        t("mh", () -> l.findVirtual(MethodHandle.class, "invoke", mt(int.class, int.class)).invoke(MethodHandles.identity(long.class), 3));
        t("mh", () -> l.findVirtual(MethodHandle.class, "type", mt(MethodType.class)).invoke(MethodHandles.identity(long.class)));
        t("mh", () -> l.findVirtual(VarHandle.class, "get", mt(int.class, C.class)).isVarargsCollector());
        t("mh", () -> l.findVirtual(MethodHandle.class, "invokeExact", mt(Object.class, Object[].class)));
        t("mh", () -> l.unreflect(MethodHandle.class.getMethod("invokeExact", Object[].class)).invoke(MethodHandles.identity(long.class), new Object[0]));
        t("ste", () -> l.findStatic(I.class, "def", mt(int.class)));
        t("ste", () -> l.bind(c, "none", mt(int.class)).invoke());
        t("ste", () -> l.bind(c, "pr", mt(int.class)));
        t("ste", () -> l.unreflect(I.class.getDeclaredMethod("pr")).invoke(c));
        t("ste", () -> l.revealDirect(l.unreflect(I.class.getDeclaredMethod("pr"))));
        t("ste", () -> pub.unreflect(I.class.getDeclaredMethod("pr")));
        t("ste", () -> pub.unreflect(I.class.getDeclaredMethod("def")));
        t("ste", () -> l.unreflect(Object.class.getMethod("hashCode")).type());
        t("ste", () -> l.revealDirect(l.unreflect(Object.class.getMethod("hashCode"))));
        t("cce", () -> l.findVirtual(C.class, "abs", mt(int.class)).invoke((Object) "s"));
        t("cce", () -> l.findVirtual(C.class, "abs", mt(int.class)).invokeWithArguments());
        t("desc", () -> l.findVirtual(C.class, "abs", mt(int.class)).toString());
    }
}
