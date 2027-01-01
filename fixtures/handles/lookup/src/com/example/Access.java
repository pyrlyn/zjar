package com.example;

import java.lang.invoke.*;
import java.lang.reflect.*;
import java.util.*;

/** The access of lookups of other classes. */
public class Access extends com.example.q.Other {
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
            s = n + " " + (o instanceof MethodHandle h ? "" + h.type() : o);
        } catch (Throwable e) {
            s = n + " ! " + e + (e.getCause() != null ? " / " + e.getCause() : "");
        }
        // Java finds the cause at different places, with different texts.
        System.out.println(s.replaceAll("@[0-9a-f]+", "@").replaceAll("(NoSuchMethodError: ).*", "$1"));
    }

    public static class P {
        public int a() {
            return 1;
        }
        protected int b() {
            return 2;
        }
        int c() {
            return 3;
        }
        private int d() {
            return 4;
        }

        public static int sa() {
            return 1;
        }
        protected static int sb() {
            return 1;
        }

        static int sc() {
            return 1;
        }
        private static int sd() {
            return 1;
        }
        public int fa;
        protected int fb;
        int fc;
        private int fd;
        public static int fsa;
        static int fsc;
        public P() {
        }
        protected P(int i) {
        }
        P(long l) {
        }
        private P(char c) {
        }
    }

    static class K {
        public int a() {
            return 1;
        }
        private int d() {
            return 4;
        }
        public int fa;
        public K() {
        }
        private int fd;

        static {
            System.out.println("init K");
        }
        static int s = 1;

        static int sm() {
            return 2;
        }
    }

    static class K2 {
        static {
            System.out.println("init K2");
        }
        static int s = 1;

        static int sm() {
            return 2;
        }
        K2() {
        }
        int x;
    }

    static class K3 {
        static {
            System.out.println("init K3");
        }
        static int s = 1;

        static int sm() {
            return 2;
        }
    }

    static class K4 {
        static {
            System.out.println("init K4");
        }
        static int s = 1;

        static int sm() {
            return 2;
        }
    }

    interface J {
        int j();

        static int sj() {
            return 1;
        }
    }

    public static void main(String[] x) throws Throwable {
        MethodHandles.Lookup l = MethodHandles.lookup();
        Map<String, MethodHandles.Lookup> ls = new LinkedHashMap<>();
        ls.put("full", l);
        ls.put("pub", MethodHandles.publicLookup());
        for (int m : new int[] {1, 2, 4, 8, 16}) ls.put("drop" + m, l.dropLookupMode(m));
        ls.put("inP", l.in(P.class));
        ls.put("inO", l.in(com.example.q.Other.class));
        ls.put("inS", l.in(String.class));
        ls.put("pO", MethodHandles.privateLookupIn(com.example.q.Other.class, l));
        ls.put("none", l.dropLookupMode(1));
        ls.put("inOd", l.in(com.example.q.Other.class).dropLookupMode(16));
        ls.put("inSS", l.in(String.class).in(Integer.class));
        ls.put("inSb", l.in(String.class).in(Access.class));
        ls.put("inSO", l.in(String.class).in(com.example.q.Other.class));
        for (Map.Entry<String, MethodHandles.Lookup> e : ls.entrySet()) {
            MethodHandles.Lookup k = e.getValue();
            String n = e.getKey();
            System.out.println("== " + n + " " + k + " " + k.lookupModes() + " " + k.previousLookupClass());
            for (Class<?> c : new Class<?>[] {P.class, K.class, com.example.q.Other.class, String.class}) {
                t(n + " acc " + c.getName(), () -> k.accessClass(c));
                for (String m : c == P.class ? new String[] {"a", "b", "c", "d", "no"} : c == K.class ? new String[] {"a", "d",
                        "no"} : c == String.class ? new String[] {"length"} : new String[] {"mpub", "mprot", "mpack", "mpriv"}) t(n + " vi " + c.getName() + "."
                                + m, () -> k.findVirtual(c, m, mt(int.class)));
                for (String m : c == P.class ? new String[] {"sa", "sb", "sc", "sd",
                        "a"} : c == K.class || c == String.class ? new String[0] : new String[] {"spub", "sprot", "spack"}) t(n + " st " + c.getName() + "." + m,
                                () -> k.findStatic(c, m, mt(int.class)));
                for (String m : c == P.class ? new String[] {"fa", "fb", "fc", "fd", "no"} : c == K.class ? new String[] {"fa",
                        "fd"} : c == String.class ? new String[0] : new String[] {"pub", "prot", "pack", "priv"}) t(n + " ge " + c.getName() + "." + m,
                                () -> k.findGetter(c, m, int.class));
                if (c != String.class) for (Class<?> p : c == K.class ? new Class<?>[1] : new Class<?>[] {null, int.class, long.class, char.class}) t(n + " co "
                        + c.getName() + "(" + p, () -> k.findConstructor(c, p == null ? mt(void.class) : mt(void.class, p)));
            }
            t(n + " sp", () -> k.findSpecial(Object.class, "toString", mt(String.class), Access.class));
            t(n + " sp", () -> k.findSpecial(Object.class, "toString", mt(String.class), k.lookupClass()));
            t(n + " bind", () -> k.bind(new P(), "a", mt(int.class)));
            t(n + " bind", () -> k.bind(new P(), "d", mt(int.class)));
            t(n + " un", () -> k.unreflect(P.class.getDeclaredMethod("d")));
            t(n + " un", () -> k.unreflect(P.class.getDeclaredMethod("c")));
            t(n + " un", () -> k.unreflect(P.class.getDeclaredMethod("sd")));
            t(n + " un", () -> k.unreflectGetter(P.class.getDeclaredField("fd")));
            t(n + " un", () -> k.unreflectConstructor(P.class.getDeclaredConstructor(char.class)));
            t(n + " rev", () -> k.revealDirect(l.findVirtual(P.class, "a", mt(int.class))));
            t(n + " rev", () -> k.revealDirect(l.findVirtual(P.class, "d", mt(int.class))));
            t(n + " priv", () -> MethodHandles.privateLookupIn(P.class, k));
            t(n + " cls", () -> k.findClass("Access$K"));
            t(n + " cls", () -> k.findClass("java.lang.String"));
            t(n + " init", () -> k.ensureInitialized(P.class));
        }
        t("J", () -> l.findStatic(J.class, "no", mt(int.class)));
        t("J", () -> l.findVirtual(J.class, "no", mt(int.class, String.class, int[].class)));
        t("J", () -> l.findStatic(J.class, "j", mt(int.class)));
        t("J", () -> l.findVirtual(J.class, "sj", mt(int.class)));
        t("J", () -> l.findVirtual(Access.class, "no", mt(J.class, J[].class, long[][].class)));
        t("K2", () -> {
            MethodHandle g = l.findStaticGetter(K2.class, "s", int.class);
            System.out.println("got");
            return g.invoke();
        });
        t("K3", () -> {
            VarHandle g = l.findStaticVarHandle(K3.class, "s", int.class);
            System.out.println("got");
            return g.get();
        });
        t("K4", () -> {
            MethodHandle g = l.findStatic(K4.class, "sm", mt(int.class));
            System.out.println("got");
            return g.invoke();
        });
        t("mod", () -> l.findStatic(Access.class, "<x", mt(int.class)));
        t("mod", () -> l.findVirtual(Access.class, "", mt(int.class)));
        t("mod", () -> l.findVirtual(MethodHandle.class, "invokeExact", mt(int.class, String.class)));
        t("mod", () -> l.findVirtual(MethodHandle.class, "invoke", mt(int.class, String.class)));
        t("mod", () -> l.findVirtual(VarHandle.class, "get", mt(int.class, String.class)));
        t("mod", () -> l.findStatic(Access.class, "main", mt(void.class, String[].class)).isVarargsCollector());
        t("narrow", () -> l.findVirtual(com.example.q.Other.class, "mprot", mt(int.class)).invoke(new com.example.q.Other()));
        t("narrow", () -> l.findVirtual(com.example.q.Other.class, "mprot", mt(int.class)).invoke(new Access()));
        t("narrow", () -> l.bind(new com.example.q.Other(), "mprot", mt(int.class)));
        t("narrow", () -> l.bind(new Access(), "mprot", mt(int.class)).invoke());
        t("narrow", () -> l.findSpecial(com.example.q.Other.class, "mprot", mt(int.class), Access.class).invoke(new Access()));
        t("narrow", () -> l.findSpecial(com.example.q.Other.class, "mpack", mt(int.class), Access.class));
        t("narrow", () -> l.findSpecial(com.example.q.Other.class, "mpriv", mt(int.class), Access.class));
        t("narrow", () -> l.findSpecial(String.class, "length", mt(int.class), Access.class));
        t("narrow", () -> l.findSpecial(Runnable.class, "run", mt(void.class), Access.class));
        t("narrow", () -> l.findSpecial(com.example.q.Other.class, "no", mt(void.class), Access.class));
        t("narrow", () -> l.findSpecial(com.example.q.Other.class, "<init>", mt(void.class), Access.class));
    }
}
