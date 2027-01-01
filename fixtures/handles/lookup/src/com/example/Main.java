package com.example;

import java.lang.invoke.*;
import java.lang.reflect.*;
import java.util.*;

/** What a lookup finds, and what it refuses. */
public class Main extends com.example.q.Other {
    interface Act {
        Object run() throws Throwable;
    }

    static void t(String n, Act c) {
        String s;
        try {
            Object o = c.run();
            s = n + " " + (o instanceof Object[] a ? Arrays.deepToString(a) : o == null ? "null" : o);
        } catch (Throwable e) {
            s = n + " ! " + e + (e.getCause() != null ? " / " + e.getCause() : "");
        }
        // Java finds the cause at different places, with different texts.
        System.out.println(s.replaceAll("@[0-9a-f]+", "@").replaceAll("(NoSuchMethodError: ).*", "$1"));
    }

    static MethodType mt(Class<?> r, Class<?>... p) {
        return MethodType.methodType(r, p);
    }

    interface I {
        int abs();
        default int def() {
            return 1;
        }

        static int st() {
            return 2;
        }
        private int pr() {
            return 3;
        }
    }

    static abstract class B implements I {
        int over() {
            return 10;
        }
        private int hidden() {
            return 11;
        }

        static int bs() {
            return 12;
        }
        final int fin() {
            return 13;
        }
        protected Object co() {
            return "b";
        }
        B() {
        }
    }

    static class C extends B {
        int over() {
            return 20;
        }
        private int hidden() {
            return 21;
        }
        public int abs() {
            return 22;
        }
        protected String co() {
            return "c";
        }
        int f = 1;
        final int g = 2;
        static int s = 3;
        static final int t = 4;
        volatile String v = "v";
        private long p = 5;
        C() {
        }
        private C(int f) {
            this.f = f;
        }
        C(int... x) {
            f = x.length;
        }

        static String va(int... x) {
            return "va" + x.length;
        }
        <T extends Number> T gen(T t) {
            return t;
        }
    }
    enum E {
        A
    }
    record R(int a) {
    }
    @interface An {
    }

    public static void main(String[] a) throws Throwable {
        Access.main(a);
        MethodHandles.Lookup l = MethodHandles.lookup(), pub = MethodHandles.publicLookup();
        t("lookup", () -> l + " " + l.lookupClass() + " " + l.lookupModes() + " " + l.previousLookupClass() + " " + l.hasPrivateAccess() + l.hasFullPrivilegeAccess());
        t("public", () -> pub + " " + pub.lookupClass() + " " + pub.lookupModes() + " " + pub.previousLookupClass() + " " + pub.hasPrivateAccess()
                + pub.hasFullPrivilegeAccess());
        t("st", () -> l.findStatic(B.class, "bs", mt(int.class)).invoke());
        t("st", () -> l.findStatic(C.class, "bs", mt(int.class)).invoke());
        t("st", () -> l.findStatic(C.class, "nope", mt(int.class)));
        t("st", () -> l.findStatic(C.class, "bs", mt(long.class)));
        t("st", () -> l.findStatic(C.class, "over", mt(int.class)));
        t("st", () -> l.findStatic(I.class, "st", mt(int.class)).invoke());
        t("st", () -> l.findStatic(B.class, "st", mt(int.class)));
        t("st", () -> l.findStatic(null, "x", mt(int.class)));
        t("st", () -> l.findStatic(C.class, null, mt(int.class)));
        t("st", () -> l.findStatic(C.class, "bs", null));
        t("st", () -> l.findStatic(C.class, "<clinit>", mt(void.class)));
        t("st", () -> l.findStatic(C.class, "va", mt(String.class, int[].class)).isVarargsCollector());
        t("st", () -> l.findStatic(int.class, "va", mt(String.class)));
        t("st", () -> l.findStatic(int[].class, "va", mt(String.class)));
        t("vi", () -> l.findVirtual(B.class, "over", mt(int.class)).invoke(new C()));
        t("vi", () -> l.findVirtual(C.class, "over", mt(int.class)).type());
        t("vi", () -> l.findVirtual(C.class, "fin", mt(int.class)).type());
        t("vi", () -> l.findVirtual(C.class, "fin", mt(int.class)).invoke(new C()));
        t("vi", () -> l.findVirtual(C.class, "def", mt(int.class)).invoke(new C()));
        t("vi", () -> l.findVirtual(I.class, "def", mt(int.class)).invoke(new C()));
        t("vi", () -> l.findVirtual(I.class, "abs", mt(int.class)).invoke(new C()));
        t("vi", () -> l.findVirtual(B.class, "abs", mt(int.class)).invoke(new C()));
        t("vi", () -> l.findVirtual(I.class, "pr", mt(int.class)).invoke(new C()));
        t("vi", () -> l.findVirtual(B.class, "hidden", mt(int.class)).invoke(new C()));
        t("vi", () -> l.findVirtual(C.class, "hidden", mt(int.class)).invoke(new C()));
        t("vi", () -> l.findVirtual(C.class, "bs", mt(int.class)));
        t("vi", () -> l.findVirtual(C.class, "co", mt(Object.class)).invoke(new C()));
        t("vi", () -> l.findVirtual(C.class, "co", mt(String.class)).invoke(new C()));
        t("vi", () -> l.findVirtual(B.class, "co", mt(String.class)));
        t("vi", () -> l.findVirtual(C.class, "toString", mt(String.class)).type());
        t("vi", () -> l.findVirtual(I.class, "hashCode", mt(int.class)).type());
        t("vi", () -> l.findVirtual(C.class, "<init>", mt(void.class)));
        t("vi", () -> l.findVirtual(C.class, "gen", mt(Number.class, Number.class)).invoke(new C(), 3));
        t("vi", () -> l.findVirtual(int[].class, "clone", mt(Object.class)).invoke(new int[2]).getClass());
        t("vi", () -> l.findVirtual(int[].class, "hashCode", mt(int.class)).type());
        t("co", () -> ((C) l.findConstructor(C.class, mt(void.class)).invoke()).f);
        t("co", () -> ((C) l.findConstructor(C.class, mt(void.class, int.class)).invoke(7)).f);
        t("co", () -> l.findConstructor(C.class, mt(void.class, int[].class)).isVarargsCollector());
        t("co", () -> ((C) l.findConstructor(C.class, mt(void.class, int[].class)).invoke(7, 8)).f);
        t("co", () -> l.findConstructor(C.class, mt(C.class)));
        t("co", () -> l.findConstructor(C.class, mt(void.class, String.class)));
        t("co", () -> l.findConstructor(B.class, mt(void.class)).invoke());
        t("co", () -> l.findConstructor(int[].class, mt(void.class, int.class)));
        t("co", () -> l.findConstructor(C.class, mt(void.class)));
        t("co", () -> l.findConstructor(I.class, mt(void.class)));
        t("co", () -> l.findConstructor(E.class, mt(void.class, String.class, int.class)));
        t("co", () -> l.findConstructor(R.class, mt(void.class, int.class)).invoke(4));
        t("sp", () -> l.findSpecial(B.class, "over", mt(int.class), C.class));
        t("sp", () -> l.findSpecial(Object.class, "toString", mt(String.class), Main.class).type());
        t("sp", () -> l.findSpecial(Main.class, "toString", mt(String.class), Main.class).type());
        t("sp", () -> l.findSpecial(C.class, "toString", mt(String.class), Main.class));
        t("sp", () -> l.in(C.class).findSpecial(B.class, "over", mt(int.class), C.class).invoke(new C()));
        t("sp", () -> MethodHandles.privateLookupIn(C.class, l).findSpecial(B.class, "over", mt(int.class), C.class).invoke(new C()));
        t("sp", () -> MethodHandles.privateLookupIn(C.class, l).findSpecial(B.class, "abs", mt(int.class), C.class));
        t("sp", () -> MethodHandles.privateLookupIn(I.class, l).findSpecial(I.class, "def", mt(int.class), I.class).invoke(new C()));
        t("sp", () -> MethodHandles.privateLookupIn(C.class, l).findSpecial(I.class, "def", mt(int.class), C.class));
        t("sp", () -> MethodHandles.privateLookupIn(C.class, l).findSpecial(B.class, "bs", mt(int.class), C.class));
        t("sp", () -> MethodHandles.privateLookupIn(C.class, l).findSpecial(B.class, "over", mt(int.class), C.class).invoke((B) null));
        t("sp", () -> pub.findSpecial(Object.class, "toString", mt(String.class), Object.class));
        t("sp", () -> l.findSpecial(Object.class, "toString", mt(String.class), null));
        C c = new C();
        t("ge", () -> l.findGetter(C.class, "f", int.class).invoke(c));
        t("ge", () -> l.findGetter(C.class, "f", int.class).type());
        t("ge", () -> l.findGetter(C.class, "f", long.class));
        t("ge", () -> l.findGetter(C.class, "s", int.class));
        t("ge", () -> l.findStaticGetter(C.class, "s", int.class).invoke());
        t("ge", () -> l.findStaticGetter(C.class, "f", int.class));
        t("ge", () -> l.findGetter(C.class, "no", int.class));
        t("ge", () -> l.findGetter(C.class, "p", long.class).invoke(c));
        t("ge", () -> l.findGetter(C.class, "f", int.class).invoke((C) null));
        t("ge", () -> l.findGetter(Main.class, "pub", int.class).type());
        t("ge", () -> l.findGetter(C.class, "f", null));
        t("ge", () -> l.findGetter(C.class, null, int.class));
        t("ge", () -> l.findGetter(int[].class, "length", int.class));
        t("se", () -> l.findSetter(C.class, "f", int.class).invoke(c, 9));
        t("se", () -> c.f);
        t("se", () -> l.findSetter(C.class, "g", int.class));
        t("se", () -> l.findStaticSetter(C.class, "s", int.class).invoke(8));
        t("se", () -> C.s);
        t("se", () -> l.findStaticSetter(C.class, "t", int.class));
        t("se", () -> l.findSetter(C.class, "f", int.class).type());
        t("se", () -> l.findStaticSetter(C.class, "s", int.class).type());
        t("se", () -> l.findSetter(C.class, "f", int.class).invoke((C) null, 1));
        t("vh", () -> l.findVarHandle(C.class, "f", int.class));
        t("vh", () -> l.findVarHandle(C.class, "g", int.class));
        t("vh", () -> l.findStaticVarHandle(C.class, "s", int.class));
        t("vh", () -> l.findVarHandle(C.class, "s", int.class));
        t("vh", () -> l.findStaticVarHandle(C.class, "f", int.class));
        t("vh", () -> l.findVarHandle(C.class, "no", int.class));
        t("vh", () -> l.findVarHandle(C.class, "f", long.class));
        t("bi", () -> l.bind(c, "over", mt(int.class)).invoke());
        t("bi", () -> l.bind(c, "over", mt(int.class)).type());
        t("bi", () -> l.bind(c, "no", mt(int.class)));
        t("bi", () -> l.bind(null, "no", mt(int.class)));
        t("bi", () -> l.bind("x", "length", mt(int.class)).invoke());
        t("bi", () -> l.bind(c, "bs", mt(int.class)));
        t("un", () -> l.unreflect(C.class.getDeclaredMethod("over")).invoke(c));
        t("un", () -> l.unreflect(C.class.getDeclaredMethod("hidden")).invoke(c));
        t("un", () -> l.unreflect(C.class.getDeclaredMethod("va", int[].class)).invoke(1, 2));
        t("un", () -> pub.unreflect(C.class.getDeclaredMethod("hidden")));
        t("un", () -> {
            Method m = C.class.getDeclaredMethod("hidden");
            m.setAccessible(true);
            return pub.unreflect(m).invoke(c);
        });
        t("un", () -> l.unreflectConstructor(C.class.getDeclaredConstructor(int.class)).type());
        t("un", () -> l.unreflectGetter(C.class.getDeclaredField("f")).invoke(c));
        t("un", () -> l.unreflectGetter(C.class.getDeclaredField("s")).invoke());
        t("un", () -> l.unreflectSetter(C.class.getDeclaredField("f")).type());
        t("un", () -> l.unreflectSetter(C.class.getDeclaredField("g")));
        t("un", () -> {
            Field f = C.class.getDeclaredField("g");
            f.setAccessible(true);
            l.unreflectSetter(f).invoke(c, 77);
            return f.get(c);
        });
        t("un", () -> {
            Field f = C.class.getDeclaredField("t");
            f.setAccessible(true);
            return l.unreflectSetter(f);
        });
        t("un", () -> l.unreflectVarHandle(C.class.getDeclaredField("v")).get(c));
        t("un", () -> l.unreflect(null));
        t("un", () -> MethodHandles.privateLookupIn(C.class, l).unreflectSpecial(B.class.getDeclaredMethod("over"), C.class).invoke(c));
        String[] ms = {
            "mpub", "mprot", "mpack", "mpriv"
        };
        for (String m : ms) {
            t("ac " + m, () -> l.findVirtual(com.example.q.Other.class, m, mt(int.class)).type());
            t("ac " + m, () -> l.findVirtual(Main.class, m, mt(int.class)).type());
            t("ac " + m, () -> pub.findVirtual(com.example.q.Other.class, m, mt(int.class)).type());
        }
        for (String f : new String[] {"pub", "prot", "pack", "priv"}) {
            t("ac " + f, () -> l.findGetter(com.example.q.Other.class, f, int.class).type());
            t("ac " + f, () -> pub.findGetter(com.example.q.Other.class, f, int.class).type());
            t("ac " + f, () -> l.findVarHandle(com.example.q.Other.class, f, int.class).coordinateTypes());
        }
        for (Class<?> p : new Class<?>[] {int.class, long.class, char.class}) t("ac <init>", () -> l.findConstructor(com.example.q.Other.class, mt(void.class,
                p)).type());
        for (String s : new String[] {"spub", "sprot", "spack"}) {
            t("ac " + s, () -> l.findStatic(com.example.q.Other.class, s, mt(int.class)).invoke());
            t("ac " + s, () -> pub.findStatic(com.example.q.Other.class, s, mt(int.class)).invoke());
        }
        t("ac hid", () -> l.findVirtual(com.example.q.Other.hid().getClass(), "x", mt(int.class)));
        t("ac pub", () -> pub.findVirtual(C.class, "abs", mt(int.class)));
        t("ac str", () -> pub.findVirtual(String.class, "length", mt(int.class)).invoke("abc"));
        t("ac str", () -> pub.findStatic(String.class, "valueOf", mt(String.class, Object.class)).invoke(1));
        t("in", () -> l.in(C.class) + " " + l.in(C.class).lookupModes());
        t("in", () -> l.in(Main.class) == l);
        t("in", () -> l.in(com.example.q.Other.class) + " " + l.in(com.example.q.Other.class).lookupModes());
        t("in", () -> l.in(String.class) + " " + l.in(String.class).lookupModes() + " " + l.in(String.class).previousLookupClass());
        t("in", () -> pub.in(C.class) + " " + pub.in(C.class).lookupModes());
        t("in", () -> l.in(null));
        t("in", () -> l.in(int.class));
        t("in", () -> l.in(int[].class));
        for (int m : new int[] {1, 2, 4, 8, 16, 32, 64, 0, 3}) t("drop" + m, () -> l.dropLookupMode(m) + " " + l.dropLookupMode(m).lookupModes());
        t("priv", () -> MethodHandles.privateLookupIn(C.class, l) + " " + MethodHandles.privateLookupIn(C.class, l).lookupModes());
        t("priv", () -> MethodHandles.privateLookupIn(com.example.q.Other.class, l).findVirtual(com.example.q.Other.class, "mpriv",
                mt(int.class)).invoke(new com.example.q.Other()));
        t("priv", () -> MethodHandles.privateLookupIn(C.class, pub));
        t("priv", () -> MethodHandles.privateLookupIn(int.class, l));
        t("priv", () -> MethodHandles.privateLookupIn(int[].class, l));
        t("priv", () -> MethodHandles.privateLookupIn(String.class, l));
        t("priv", () -> MethodHandles.privateLookupIn(null, l));
        t("priv", () -> MethodHandles.privateLookupIn(C.class, null));
        t("cls", () -> l.findClass("Main$C"));
        t("cls", () -> l.findClass("no.Such"));
        t("cls", () -> l.accessClass(C.class));
        t("cls", () -> l.accessClass(com.example.q.Other.hid().getClass()));
        t("cls", () -> l.ensureInitialized(C.class));
        t("cls", () -> pub.ensureInitialized(C.class));
        t("cls", () -> pub.accessClass(String.class));
        for (MethodHandle h : new MethodHandle[] {l.findStatic(C.class, "va", mt(String.class, int[].class)), l.findVirtual(C.class, "fin", mt(int.class)),
                l.findVirtual(I.class, "abs", mt(int.class)), l.findConstructor(C.class, mt(void.class)), l.findGetter(C.class, "f", int.class),
                        l.findStaticSetter(C.class, "s", int.class), l.findSetter(C.class, "v", String.class), l.findVirtual(C.class, "hidden", mt(int.class)),
                                MethodHandles.privateLookupIn(C.class, l).findSpecial(B.class, "over", mt(int.class), C.class), l.findStaticGetter(C.class, "t",
                                        int.class)}) t("reveal", () -> {
            MethodHandleInfo i = l.revealDirect(h);
            return i + " " + i.getReferenceKind() + " " + i.getDeclaringClass() + " " + i.getName() + " " + i.getMethodType() + " " + i.getModifiers() + " "
                    + i.isVarArgs() + " " + i.reflectAs(Member.class, l);
        });
        t("reveal", () -> l.revealDirect(l.findStatic(C.class, "bs", mt(int.class)).asType(mt(long.class))));
        t("reveal", () -> pub.revealDirect(l.findVirtual(C.class, "hidden", mt(int.class))));
        t("reveal", () -> MethodHandles.reflectAs(Method.class, l.findVirtual(C.class, "over", mt(int.class))));
        t("reveal", () -> MethodHandles.reflectAs(Field.class, l.findVirtual(C.class, "over", mt(int.class))));
        for (int i = -1; i < 11; i++) {
            int k = i;
            t("kind" + i, () -> MethodHandleInfo.referenceKindToString(k));
        }
        t("info", () -> MethodHandleInfo.toString(5, C.class, "x", mt(int.class)));
    }
}
