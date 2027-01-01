package com.example;

import java.lang.invoke.*;
import java.lang.runtime.ObjectMethods;
import java.util.*;

/** Calls the factory of the methods of records itself. */
public class Main {
    record Two(Object a, int i, Object b) {
    }

    static class Say {
        String n;
        Say(String n) {
            this.n = n;
        }
        public boolean equals(Object o) {
            System.out.println("equals " + n);
            return this == o;
        }
        public int hashCode() {
            System.out.println("hash " + n);
            return 3;
        }
        public String toString() {
            System.out.println("text " + n);
            return n;
        }
    }

    interface A {
        Object r() throws Throwable;
    }

    static void t(String n, A a) {
        try {
            Object o = a.r();
            System.out.println(n + " " + o);
        } catch (Throwable x) {
            System.out.print(n + " ! " + x);
            for (Throwable c = x.getCause(); c != null; c = c.getCause()) System.out.print(" / " + c);
            System.out.println();
        }
    }

    static MethodType m(Class<?> r, Class<?>... p) {
        return MethodType.methodType(r, p);
    }

    static class P {
        int i;
        long j;
        float f;
        double d;
        boolean z;
        char c;
        byte b;
        short s;
        String t;
        Object o;
        P(int i, long j, float f, double d, boolean z, char c, byte b, short s, String t, Object o) {
            this.i = i;
            this.j = j;
            this.f = f;
            this.d = d;
            this.z = z;
            this.c = c;
            this.b = b;
            this.s = s;
            this.t = t;
            this.o = o;
        }
    }

    static class Q extends P {
        Q() {
            super(1, 2, 3, 4, true, 'x', (byte) 5, (short) 6, "t", null);
        }
    }
    record R(int a, String b) {
    }

    static class Bad {
        public int hashCode() {
            throw new IllegalStateException("h");
        }
        public boolean equals(Object o) {
            throw new IllegalStateException("e");
        }
        public String toString() {
            throw new IllegalStateException("s");
        }
    }

    public static void main(String[] args) throws Throwable {
        MethodHandles.Lookup l = MethodHandles.lookup(), p = MethodHandles.publicLookup();
        Class<P> C = P.class;
        Class<?> B = boolean.class, O = Object.class, I = int.class;
        String[] names = {
            "i", "j", "f", "d", "z", "c", "b", "s", "t", "o"
        };
        Class<?>[] types = {
            I, long.class, float.class, double.class, B, char.class, byte.class, short.class, String.class, O
        };
        MethodHandle[] g = new MethodHandle[10];
        for (int i = 0; i < 10; i++) g[i] = l.findGetter(C, names[i], types[i]);
        String all = String.join(";", names);
        MethodType E = m(B, C, O), H = m(I, C), T = m(String.class, C);
        CallSite eq = (CallSite) ObjectMethods.bootstrap(l, "equals", E, C, all, g), ha = (CallSite) ObjectMethods.bootstrap(l, "hashCode", H, C, all, g),
                to = (CallSite) ObjectMethods.bootstrap(l, "toString", T, C, all, g);
        t("site", () -> eq.getClass() + " " + eq.type() + ha.type() + to.type());
        P[] v = {
            new P(1, 2, 3, 4, true, 'x', (byte) 5, (short) 6, "t", null), new Q(), new P(1, 2, 3, 4, true, 'x', (byte) 5, (short) 6, new String("t"), null),
                    new P(1, 2, 0f, 0d, true, 'x', (byte) 5, (short) 6, "t", 1), new P(1, 2, -0f, 0d, true, 'x', (byte) 5, (short) 6, "t", 1), new P(1, 2,
                            Float.NaN, Double.NaN, false, 'x', (byte) -5, (short) 6, null, 1), new P(1, 2, Float.intBitsToFloat(0x7fc00001), Double.NaN, false,
                                    'x', (byte) -5, (short) 6, null, 1), new P(1, 1L << 33, 3, 4, true, 'x', (byte) 5, (short) 6, "t", List.of(1)), null
        };
        for (int a = 0; a < v.length; a++) {
            int x = a;
            t("h" + a, () -> (int) ha.getTarget().invokeExact(v[x]));
            t("s" + a, () -> (String) to.getTarget().invokeExact(v[x]));
            for (int b = 0; b < v.length; b++) {
                int y = b;
                t("e" + a + b, () -> (boolean) eq.getTarget().invokeExact(v[x], (Object) v[y]));
            }
            t("ex" + a, () -> (boolean) eq.getTarget().invokeExact(v[x], (Object) "s"));
        }
        t("none", () -> ((CallSite) ObjectMethods.bootstrap(l, "toString", T, C, "")).getTarget().invoke(v[0]));
        t("none", () -> ((CallSite) ObjectMethods.bootstrap(l, "hashCode", H, C, "")).getTarget().invoke(v[0]));
        t("none", () -> ((CallSite) ObjectMethods.bootstrap(l, "equals", E, C, "")).getTarget().invoke(v[0], v[3]));
        t("none", () -> ((CallSite) ObjectMethods.bootstrap(l, "equals", E, C, "")).getTarget().invoke(v[0], "x"));
        t("none", () -> ((CallSite) ObjectMethods.bootstrap(l, "equals", E, C, "")).getTarget().invoke((P) null, null));
        t("none", () -> ((CallSite) ObjectMethods.bootstrap(l, "toString", T, C, "")).getTarget().invoke((P) null));
        for (String n : new String[] {"equals", "hashCode", "toString"}) t("cls " + n, () -> {
            Object o = ObjectMethods.bootstrap(l, n, MethodHandle.class, C, all, g);
            return o.getClass().getSimpleName().contains("MethodHandle") || o instanceof MethodHandle ? "" + o : o;
        });
        P bad = new P(1, 2, 0f, 0d, true, 'x', (byte) 5, (short) 6, "t", new Bad());
        t("bad", () -> (int) ha.getTarget().invokeExact(bad));
        t("bad", () -> (String) to.getTarget().invokeExact(bad));
        t("bad", () -> (boolean) eq.getTarget().invokeExact(bad, (Object) new P(1, 2, 0f, 0d, true, 'x', (byte) 5, (short) 6, "t", 2)));
        t("bad", () -> (boolean) eq.getTarget().invokeExact(bad, (Object) bad));
        t("ord", () -> {
            P w = new P(2, 2, 0f, 0d, true, 'x', (byte) 5, (short) 6, "t", new Bad());
            return (boolean) eq.getTarget().invokeExact(bad, (Object) w);
        });
        Say a1 = new Say("a"), b1 = new Say("b");
        Two r1 = new Two(a1, 1, b1), r2 = new Two(a1, 2, b1), r3 = new Two(a1, 1, null), r4 = new Two(null, 1, b1);
        MethodHandle[] tg = {
            l.findVirtual(Two.class, "a", m(O)), l.findVirtual(Two.class, "i", m(I)), l.findVirtual(Two.class, "b", m(O))
        };
        MethodHandle te = ((CallSite) ObjectMethods.bootstrap(l, "equals", m(B, Two.class, O), Two.class, "a;i;b", tg)).getTarget();
        for (Two y : new Two[] {r1, r2, r3, r4, new Two(a1, 1, b1)}) for (Two z : new Two[] {r1, r2, r3, r4}) {
            t("say", () -> y.equals(z));
            t("say", () -> te.invoke(y, z));
        }
        t("say", () -> r1.hashCode());
        t("say", () -> r1.toString());
        class X {
            void x(String n, MethodHandles.Lookup k, String name, TypeDescriptor y, Class<?> c, String s, MethodHandle... h) {
                t(n, () -> {
                    Object o = ObjectMethods.bootstrap(k, name, y, c, s, h);
                    return o instanceof CallSite e ? e.type() : o;
                });
            }
        }
        X x = new X();
        MethodHandle[] one = {
            g[0]
        };
        x.x("type", l, "equals", H, C, "i", one);
        x.x("type", l, "hashCode", E, C, "i", one);
        x.x("type", l, "toString", H, C, "i", one);
        x.x("type", l, "equals", m(B, O, O), C, "i", one);
        x.x("type", l, "toString", m(O, C), C, "i", one);
        x.x("type", l, "equals", m(B, C, C), C, "i", one);
        x.x("type", l, "other", H, C, "i", one);
        x.x("type", l, "toString", String.class, C, "i", one);
        x.x("type", l, "hashCode", m(I, O), C, "i", one);
        x.x("num", l, "toString", T, C, "i;j", one);
        x.x("num", l, "toString", T, C, "", one);
        x.x("num", l, "toString", T, C, "i");
        x.x("num", l, "equals", E, C, "i;j", one);
        x.x("num", l, "hashCode", H, C, "i;j", one);
        x.x("num", l, "toString", T, C, null, one);
        x.x("num", l, "equals", E, C, null, one);
        x.x("num", l, "toString", T, C, "i;", one);
        x.x("num", l, "toString", T, C, ";", one);
        x.x("num", l, "toString", T, C, "i;;", one);
        x.x("nul", null, "toString", T, C, "i", one);
        x.x("nul", l, null, T, C, "i", one);
        x.x("nul", l, "toString", null, C, "i", one);
        x.x("nul", l, "toString", T, null, "i", one);
        x.x("nul", l, "toString", T, C, "i", (MethodHandle[]) null);
        x.x("nul", l, "toString", T, C, "i", (MethodHandle) null);
        x.x("nul", l, "equals", E, C, "i", (MethodHandle) null);
        x.x("nul", l, "hashCode", H, C, "i", (MethodHandle) null);
        x.x("nul", null, "hashCode", H, C, "i", one);
        x.x("nul", null, "equals", E, C, "i", one);
        x.x("pub", p, "toString", T, C, "i", one);
        MethodHandle two = l.findVirtual(C, "equals", m(B, O)), st = MethodHandles.constant(I, 4), other = l.findVirtual(String.class, "length", m(I));
        for (String n : new String[] {"equals", "hashCode", "toString"}) {
            MethodType y = n.equals("equals") ? E : n.equals("hashCode") ? H : T;
            x.x("get " + n, l, n, y, C, "i", two);
            x.x("get " + n, l, n, y, C, "i", st);
            x.x("get " + n, l, n, y, C, "i", other);
            x.x("get " + n, l, n, y, C, "i", l.findVirtual(O, "hashCode", m(I)));
            x.x("get " + n, l, n, y, C, "i", MethodHandles.empty(m(void.class, C)));
        }
        t("rec", () -> ((CallSite) ObjectMethods.bootstrap(l, "toString", m(String.class, R.class), R.class, "x;y", l.findVirtual(R.class, "a", m(I)),
                l.findVirtual(R.class, "b", m(String.class)))).getTarget().invoke(new R(4, "q")));
        t("list", () -> ((CallSite) ObjectMethods.bootstrap(l, "toString", m(String.class, List.class), List.class, "n", l.findVirtual(List.class, "size",
                m(I)))).getTarget().invoke(List.of(1)));
    }
}
