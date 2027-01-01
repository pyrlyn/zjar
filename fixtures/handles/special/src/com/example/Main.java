package com.example;

import java.lang.invoke.*;
import java.lang.reflect.*;
import java.util.*;

/** Handles of methods of a superclass and of an interface, called without looking for an override. */
public class Main extends com.example.q.Other {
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
            return 4;
        }
        int va(int... x);
    }

    interface I2 {
        default int two() {
            return 1;
        }
    }

    interface I3 {
        default int two() {
            return 2;
        }
    }

    interface I4 extends I2 {
        default int two() {
            return 3;
        }
    }

    static abstract class B implements I {
        int over() {
            return 10;
        }
        abstract int none();
        public int va(int... x) {
            return x.length;
        }

        static int bst() {
            return 1;
        }
    }

    static class C extends B implements I4, I2 {
        public int abs() {
            return 22;
        }
        int over() {
            return 20;
        }
        int none() {
            return 5;
        }
        transient int tr = 1;
        String str = "s";
        int[] arr = {
            1
        };
        final int fin = 1;
        static final int SF = 2;
        C(int... x) {
        }
        private final int pfin = 3;
        private static int ps = 4;
        volatile List<String> list;
    }
    record R(int a) {
    }

    static class Sub extends Main {
        int z;
    }
    enum E {
        A
    }

    static String info(MethodHandles.Lookup l, MethodHandle h) {
        MethodHandleInfo i = l.revealDirect(h);
        return i + " " + i.getReferenceKind() + " " + i.getDeclaringClass() + " " + i.getModifiers() + " " + i.isVarArgs() + " " + i.getMethodType();
    }

    public static void main(String[] x) throws Throwable {
        Kinds.main(x);
        Copies.main(x);
        MethodHandles.Lookup l = MethodHandles.lookup(), pub = MethodHandles.publicLookup(), inS = l.in(String.class);
        C c = new C();
        for (Class<?>[] p : new Class<?>[][] {{int[].class}, {String[].class}, {String.class}, {int[][].class}, {C.class}, {C[].class}, {List.class}, {int.class,
                String.class}, {Object.class}, {Main.class}}) {
            t("no" + Arrays.toString(p), () -> l.findStatic(C.class, "no", mt(void.class, p)));
            t("nov" + Arrays.toString(p), () -> l.findVirtual(C.class, "no", mt(p[0])));
            t("noc" + Arrays.toString(p), () -> l.findConstructor(C.class, mt(void.class, p)));
        }
        t("fld", () -> l.findGetter(C.class, "str", Object.class));
        t("fld", () -> l.findStaticGetter(C.class, "str", String.class));
        t("fld", () -> l.findStaticGetter(C.class, "arr", int[].class));
        t("fld", () -> l.findStaticGetter(C.class, "list", List.class));
        t("fld", () -> l.findGetter(C.class, "no", String[][].class));
        t("bind", () -> l.bind(c, "va", mt(int.class, int[].class)));
        t("bind", () -> l.bind(c, "def", mt(int.class)).invoke());
        t("bind", () -> l.bind(c, null, mt(int.class)));
        t("bind", () -> l.bind(c, "x", null));
        t("bind", () -> l.bind(new int[1], "hashCode", mt(int.class)));
        t("bind", () -> info(l, l.bind(c, "def", mt(int.class))));
        t("bind", () -> l.bind(c, "<init>", mt(void.class)));
        t("bind", () -> l.bind(new I4() {
        }, "two", mt(int.class)));
        t("rev", () -> info(l, l.findVirtual(C.class, "def", mt(int.class))));
        t("rev", () -> info(l, l.findVirtual(I.class, "def", mt(int.class))));
        t("rev", () -> info(l, l.findVirtual(I.class, "hashCode", mt(int.class))));
        t("rev", () -> info(l, l.findVirtual(I.class, "pr", mt(int.class))));
        t("rev", () -> info(l, l.findVirtual(int[].class, "hashCode", mt(int.class))));
        t("rev", () -> info(l, l.findVirtual(C.class, "va", mt(int.class, int[].class))));
        t("rev", () -> info(l, l.findVirtual(C.class, "va", mt(int.class, int[].class)).asFixedArity()));
        t("rev", () -> info(l, l.findVirtual(C.class, "va", mt(int.class, int[].class)).withVarargs(false)));
        t("rev", () -> info(l, l.findVirtual(C.class, "va", mt(int.class, int[].class)).asVarargsCollector(int[].class)));
        t("rev", () -> info(l, l.findConstructor(C.class, mt(void.class, int[].class))));
        t("rev", () -> info(l, l.findVirtual(com.example.q.Other.class, "mprot", mt(int.class))));
        t("rev", () -> info(l, l.findGetter(C.class, "tr", int.class)));
        t("rev", () -> info(l, l.findGetter(C.class, "str", String.class)));
        t("rev", () -> info(l, l.findGetter(com.example.q.Other.class, "prot", int.class)));
        t("rev", () -> info(l, l.findStatic(I.class, "st", mt(int.class))));
        t("rev", () -> info(l, l.findVirtual(C.class, "abs", mt(int.class))));
        t("rev", () -> info(l, l.findVirtual(B.class, "abs", mt(int.class))));
        t("rev", () -> info(l, l.findVirtual(C.class, "two", mt(int.class))));
        t("rev", () -> info(l, MethodHandles.constant(int.class, 1)));
        t("rev", () -> info(l, null));
        t("rev", () -> info(l, l.unreflect(C.class.getDeclaredMethod("over"))));
        t("rev", () -> info(l, l.findVirtual(String.class, "length", mt(int.class))));
        t("rev", () -> info(l, l.findVirtual(C.class, "over", mt(int.class)).asType(mt(int.class, C.class))));
        t("rev", () -> info(l, l.findVirtual(C.class, "over", mt(int.class)).asType(mt(long.class, C.class))));
        t("rev", () -> info(pub, l.findGetter(C.class, "ps", int.class)));
        t("rev", () -> info(pub, l.findStaticGetter(C.class, "ps", int.class)));
        t("rev", () -> info(pub, l.findVirtual(com.example.q.Other.class, "mprot", mt(int.class))));
        MethodHandles.Lookup lc = MethodHandles.privateLookupIn(C.class, l), lb = MethodHandles.privateLookupIn(B.class, l);
        t("spec", () -> lc.findSpecial(B.class, "none", mt(int.class), C.class).invoke(c));
        t("spec", () -> lb.findSpecial(I.class, "abs", mt(int.class), B.class).invoke((B) c));
        t("spec", () -> lb.findSpecial(I.class, "def", mt(int.class), B.class).invoke((B) c));
        t("spec", () -> info(l, lb.findSpecial(I.class, "def", mt(int.class), B.class)));
        t("spec", () -> info(lc, lc.findSpecial(B.class, "over", mt(int.class), C.class)));
        t("spec", () -> lc.findSpecial(I4.class, "two", mt(int.class), C.class).invoke(c));
        t("spec", () -> lc.findSpecial(I2.class, "two", mt(int.class), C.class).invoke(c));
        t("spec", () -> lc.findSpecial(C.class, "over", mt(int.class), C.class).invoke(c));
        t("spec", () -> info(lc, lc.findSpecial(C.class, "over", mt(int.class), C.class)));
        t("spec", () -> lc.findSpecial(B.class, "va", mt(int.class, int[].class), C.class));
        t("spec", () -> lc.findSpecial(B.class, "over", mt(int.class), B.class));
        t("spec", () -> lc.findSpecial(null, "over", mt(int.class), C.class));
        t("spec", () -> lc.findSpecial(B.class, "no", null, C.class));
        t("spec", () -> lc.findSpecial(Object.class, "hashCode", mt(int.class), C.class));
        t("spec", () -> lc.findSpecial(I.class, "pr", mt(int.class), C.class));
        t("spec", () -> lb.findSpecial(I.class, "pr", mt(int.class), B.class));
        t("spec", () -> lb.findSpecial(I.class, "st", mt(int.class), B.class));
        t("spec", () -> lc.unreflectSpecial(I.class.getDeclaredMethod("def"), C.class));
        t("spec", () -> lb.unreflectSpecial(I.class.getDeclaredMethod("def"), B.class).invoke((B) c));
        t("spec", () -> lc.unreflectSpecial(null, C.class));
        t("spec", () -> lc.unreflectSpecial(String.class.getMethod("length"), C.class));
        t("spec", () -> l.findSpecial(I.class, "def", mt(int.class), C.class));
        t("spec", () -> lc.unreflectSpecial(B.class.getDeclaredMethod("bst"), C.class));
        t("spec", () -> lc.unreflectSpecial(Object.class.getMethod("toString"), C.class).type());
        t("spec", () -> lc.findSpecial(B.class, "bst", mt(int.class), C.class));
        t("set", () -> pub.findSetter(C.class, "pfin", int.class));
        t("set", () -> pub.in(com.example.q.Other.class).findStaticSetter(com.example.q.Other.class, "FIN", int.class));
        t("set", () -> l.findSetter(C.class, "pfin", int.class));
        t("set", () -> l.findSetter(C.class, "SF", int.class));
        t("set", () -> l.findStaticSetter(C.class, "pfin", int.class));
        t("set", () -> {
            Field f = R.class.getDeclaredField("a");
            f.setAccessible(true);
            return l.unreflectSetter(f);
        });
        t("set", () -> l.unreflectSetter(C.class.getDeclaredField("SF")));
        t("set", () -> pub.unreflectSetter(C.class.getDeclaredField("pfin")));
        t("set", () -> pub.unreflectGetter(C.class.getDeclaredField("ps")));
        t("set", () -> l.unreflectGetter(null));
        t("set", () -> l.unreflectSetter(null));
        t("set", () -> l.unreflectConstructor(null));
        t("set", () -> l.unreflectVarHandle(null));
        t("set", () -> pub.unreflectVarHandle(C.class.getDeclaredField("ps")));
        t("set", () -> {
            Field f = C.class.getDeclaredField("ps");
            f.setAccessible(true);
            return pub.unreflectVarHandle(f);
        });
        t("set", () -> {
            Field f = C.class.getDeclaredField("pfin");
            f.setAccessible(true);
            return l.unreflectVarHandle(f).isAccessModeSupported(VarHandle.AccessMode.SET);
        });
        for (int m : new int[] {1, 2, 4, 8, 16, 32, 64}) t("pdrop" + m, () -> pub.dropLookupMode(m) + " " + pub.dropLookupMode(m).lookupModes());
        MethodHandles.Lookup[] all = {
            l, pub, inS, l.dropLookupMode(2), l.dropLookupMode(4), l.dropLookupMode(8), l.dropLookupMode(16), lc
        };
        for (MethodHandles.Lookup k : all) for (Class<?> to : new Class<?>[] {Main.class, C.class, com.example.q.Other.class, String.class, Integer.class,
                Sub.class, Runnable.class}) t("in", () -> k + " " + k.in(to) + " " + k.in(to).lookupModes() + " " + k.in(to).previousLookupClass());
        for (MethodHandles.Lookup k : all) for (int m : new int[] {1, 2, 4, 8, 16, 32, 64}) t("dr", () -> k + " " + m + " " + k.dropLookupMode(m) + " "
                + k.dropLookupMode(m).lookupModes());
        t("from", () -> inS.findStatic(C.class, "x", mt(int.class)));
        t("from", () -> inS.accessClass(C.class));
        t("from", () -> l.in(String.class).in(Main.class).accessClass(String.class));
        t("from", () -> pub.in(String.class).accessClass(C.class));
        t("from", () -> inS.findStatic(C.class, "<x", null));
        t("from", () -> inS.findStatic(C.class, null, null));
        t("from", () -> inS.findGetter(C.class, null, null));
        t("from", () -> inS.findConstructor(int[].class, null));
        t("from", () -> l.findConstructor(C.class, null));
        t("from", () -> l.findConstructor(null, mt(void.class)));
        t("from", () -> l.findConstructor(int.class, mt(void.class)));
        t("from", () -> l.findStatic(C.class, "<x", null));
        t("from", () -> l.findVirtual(null, "a", mt(int.class)));
        t("from", () -> l.findGetter(null, "a", int.class));
        t("from", () -> l.findClass(null));
        t("from", () -> l.accessClass(null));
        t("from", () -> l.accessClass(int.class));
        t("from", () -> l.accessClass(C[].class));
        t("from", () -> l.accessClass(int[].class));
        t("from", () -> pub.accessClass(C[].class));
        t("from", () -> l.ensureInitialized(int.class));
        t("from", () -> l.ensureInitialized(int[].class));
        t("from", () -> l.findClass("[LLq$C;"));
        t("from", () -> pub.accessClass(C[].class));
        t("from", () -> inS.ensureInitialized(C.class));
        t("from", () -> MethodHandles.privateLookupIn(int.class, pub));
        t("from", () -> MethodHandles.privateLookupIn(int.class, null));
        MethodHandleInfo h = l.revealDirect(l.findVirtual(C.class, "over", mt(int.class))), hp = l.revealDirect(l.findVirtual(com.example.q.Other.class, "mpub",
                mt(int.class)));
        t("as", () -> h.reflectAs(Method.class, pub));
        t("as", () -> h.reflectAs(Field.class, l));
        t("as", () -> h.reflectAs(Method.class, l));
        t("as", () -> hp.reflectAs(Method.class, pub));
        t("as", () -> h.reflectAs(Method.class, null));
        t("as", () -> h.reflectAs(null, l));
        t("as", () -> MethodHandles.reflectAs(Method.class, MethodHandles.identity(int.class)));
        t("as", () -> MethodHandleInfo.toString(5, null, "a", mt(int.class)));
        t("as", () -> MethodHandleInfo.toString(0, C.class, "a", mt(int.class)));
        t("as", () -> l.revealDirect(l.findGetter(C.class, "fin", int.class)).reflectAs(Field.class, l));
        t("as", () -> l.revealDirect(l.findConstructor(C.class, mt(void.class, int[].class))).reflectAs(Constructor.class, l));
        t("misc", () -> l.findVirtual(C.class, "pr", mt(int.class)));
        t("misc", () -> l.findVirtual(C.class, "st", mt(int.class)));
        t("misc", () -> l.findVirtual(Sub.class, "mprot", mt(int.class)));
        t("misc", () -> l.findGetter(Sub.class, "prot", int.class));
        t("misc", () -> l.findVirtual(C.class, "two", mt(int.class)).invoke(c));
        t("misc", () -> l.findStatic(I.class, "abs", mt(int.class)));
        t("misc", () -> l.findStatic(C.class, "va", mt(int.class, int[].class)));
        t("misc", () -> l.findStatic(E.class, "values", mt(E[].class)).invoke().getClass());
        t("misc", () -> l.findStatic(E.class, "valueOf", mt(E.class, String.class)).invoke("B"));
        t("misc", () -> l.findStatic(Integer.class, "parseInt", mt(int.class, String.class)).invoke("x"));
        t("misc", () -> l.findVirtual(C.class, "over", mt(int.class)).invoke((C) null));
        t("misc", () -> l.findVirtual(Runnable.class, "run", mt(void.class)).invoke((Runnable) () -> {
            throw new IllegalStateException("r");
        }));
        t("eq", () -> l.equals(MethodHandles.lookup()));
        t("eq", () -> MethodHandles.publicLookup() == pub);
        t("modes", () -> MethodHandles.Lookup.PUBLIC + " " + MethodHandles.Lookup.PRIVATE + " " + MethodHandles.Lookup.PROTECTED + " "
                + MethodHandles.Lookup.PACKAGE + " " + MethodHandles.Lookup.MODULE + " " + MethodHandles.Lookup.UNCONDITIONAL + " " + MethodHandles.Lookup.ORIGINAL);
    }
}
