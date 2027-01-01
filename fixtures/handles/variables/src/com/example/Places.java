package com.example;

import java.lang.invoke.*;
import java.lang.invoke.VarHandle.AccessMode;
import java.nio.*;
import java.util.*;

/** Handles of variables in arrays, buffers and static fields. */
public class Places {
    interface Act {
        Object run() throws Throwable;
    }

    static void t(String n, Act c) {
        String s;
        try {
            Object o = c.run();
            s = n + " " + o;
        } catch (Throwable e) {
            s = n + " ! " + e + (e.getCause() != null ? " / " + e.getCause() : "");
        }
        System.out.println(s.replaceAll("@[0-9a-f]+", "@"));
    }

    static class A {
        static int x = 1;

        static {
            System.out.println("init A");
        }
    }

    static class B {
        static int x = 1;

        static {
            System.out.println("init B");
        }
        int y;
    }

    static class C {
        static int x = 1;

        static {
            System.out.println("init C");
        }

        static int m() {
            return 1;
        }
    }

    static class D {
        static int x = 1;

        static {
            System.out.println("init D");
        }
    }

    static class P {
        int a;
        protected long b;
    }

    static class Q extends P {
    }

    static Object[] vals(Class<?> c) {
        return new Object[0];
    }

    public static void main(String[] z) throws Throwable {
        MethodHandles.Lookup l = MethodHandles.lookup();
        VarHandle IA = MethodHandles.arrayElementVarHandle(int[].class), OA = MethodHandles.arrayElementVarHandle(Object[].class),
                DA = MethodHandles.arrayElementVarHandle(double[].class), ZA = MethodHandles.arrayElementVarHandle(boolean[].class);
        int[] n = null;
        int[] two = {
            1, 2
        };
        Object[] on = null;
        Object[] sa = new String[] {"a", "b"};
        for (AccessMode m : AccessMode.values()) {
            MethodHandle h = IA.toMethodHandle(m), g = OA.toMethodHandle(m), d = DA.toMethodHandle(m), b = ZA.toMethodHandle(m);
            int c = h.type().parameterCount();
            Object[] a = new Object[c], e = new Object[c], f = new Object[c], k = new Object[c], w = new Object[c];
            a[1] = 0;
            e[0] = two;
            e[1] = 2;
            f[1] = 0;
            k[0] = sa;
            k[1] = 1;
            w[0] = sa;
            w[1] = 2;
            for (int i = 2; i < c; i++) {
                a[i] = 1;
                e[i] = 1;
                f[i] = "a";
                k[i] = i == c - 1 ? (Object) 1 : "b";
                w[i] = "x";
            }
            t(m + " null", () -> h.invokeWithArguments(a));
            t(m + " out", () -> h.invokeWithArguments(e));
            t(m + " onull", () -> g.invokeWithArguments(f));
            t(m + " store", () -> g.invokeWithArguments(k));
            t(m + " oout", () -> g.invokeWithArguments(w));
            VarHandle bb = MethodHandles.byteBufferViewVarHandle(int[].class, ByteOrder.BIG_ENDIAN), ba = MethodHandles.byteArrayViewVarHandle(int[].class,
                    ByteOrder.BIG_ENDIAN);
            ByteBuffer hb = ByteBuffer.allocate(8), ro = hb.asReadOnlyBuffer();
            Object[] r = new Object[c];
            r[0] = ro;
            r[1] = 0;
            Object[] q = new Object[c];
            q[0] = ro;
            q[1] = 9;
            Object[] u = new Object[c];
            u[0] = hb;
            u[1] = 1;
            Object[] v = new Object[c];
            v[0] = hb;
            v[1] = 5;
            Object[] x = new Object[c];
            x[1] = 0;
            Object[] y = new Object[c];
            y[0] = new byte[8];
            y[1] = 5;
            Object[] yy = new Object[c];
            yy[1] = 1;
            Object[] uu = new Object[c];
            uu[0] = ro;
            uu[1] = 1;
            Object[] tiny = new Object[c];
            tiny[0] = new byte[2];
            tiny[1] = 0;
            Object[] tb = new Object[c];
            tb[0] = ByteBuffer.allocate(2);
            tb[1] = 0;
            for (int i = 2; i < c; i++) tb[i] = tiny[i] = uu[i] = yy[i] = r[i] = q[i] = u[i] = v[i] = x[i] = y[i] = 0;
            t(m + " ro", () -> bb.toMethodHandle(m).invokeWithArguments(r));
            t(m + " ro out", () -> bb.toMethodHandle(m).invokeWithArguments(q));
            t(m + " mis", () -> bb.toMethodHandle(m).invokeWithArguments(u));
            t(m + " mis out", () -> bb.toMethodHandle(m).invokeWithArguments(v));
            t(m + " bnull", () -> bb.toMethodHandle(m).invokeWithArguments(x));
            t(m + " anull", () -> ba.toMethodHandle(m).invokeWithArguments(yy));
            t(m + " amis out", () -> ba.toMethodHandle(m).invokeWithArguments(y));
            t(m + " ro mis", () -> bb.toMethodHandle(m).invokeWithArguments(uu));
            t(m + " tiny", () -> ba.toMethodHandle(m).invokeWithArguments(tiny));
            t(m + " tinyb", () -> bb.toMethodHandle(m).invokeWithArguments(tb));
        }
        System.out.println("find A");
        VarHandle a = l.findStaticVarHandle(A.class, "x", int.class);
        System.out.println("found A");
        t("A", () -> a.get());
        System.out.println("find B");
        VarHandle b = l.findVarHandle(B.class, "y", int.class);
        System.out.println("found B");
        MethodHandle bg = l.findStaticGetter(B.class, "x", int.class);
        System.out.println("getter B");
        t("B", () -> bg.invoke());
        System.out.println("find C");
        MethodHandle c = l.findStatic(C.class, "m", MethodType.methodType(int.class));
        System.out.println("found C");
        t("C", () -> c.invoke());
        System.out.println("find D");
        MethodHandle d = l.findStaticSetter(D.class, "x", int.class);
        System.out.println("found D");
        t("D", () -> {
            d.invoke(3);
            return D.x;
        });
        t("super", () -> l.findVarHandle(Q.class, "a", int.class));
        t("super", () -> l.findVarHandle(P.class, "a", int.class).get(new Q()));
        t("super", () -> l.findGetter(Q.class, "b", long.class));
        t("super", () -> l.unreflectVarHandle(P.class.getDeclaredField("a")));
        t("no", () -> l.findVarHandle(P.class, "no", int.class));
        t("no", () -> l.findStaticVarHandle(P.class, "a", int.class));
        t("no", () -> l.findVarHandle(A.class, "x", int.class));
        t("no", () -> l.findVarHandle(P.class, "a", long.class));
        t("type", () -> IA.toMethodHandle(AccessMode.GET).type());
        t("tmh", () -> IA.toMethodHandle(null));
        ByteBuffer s = ByteBuffer.allocate(24);
        s.position(4);
        ByteBuffer sl = s.slice();
        VarHandle L = MethodHandles.byteBufferViewVarHandle(long[].class, ByteOrder.BIG_ENDIAN);
        for (int i = 0; i < 9; i++) {
            int k = i;
            t("slice" + i, () -> L.getVolatile(sl, k));
        }
        sl.limit(10);
        t("lim", () -> L.get(sl, 3));
        t("lim", () -> L.get(sl, 2));
        ByteBuffer db = ByteBuffer.allocateDirect(24);
        for (int i = 0; i < 9; i++) {
            int k = i;
            t("dir" + i, () -> L.getVolatile(db, k));
        }
        VarHandle F = MethodHandles.byteArrayViewVarHandle(float[].class, ByteOrder.BIG_ENDIAN);
        byte[] fb = new byte[8];
        F.set(fb, 0, Float.intBitsToFloat(0x7f800001));
        t("nan", () -> Arrays.toString(fb) + F.compareAndSet(fb, 0, Float.intBitsToFloat(0x7f800001), 1f) + Arrays.toString(fb));
    }
}
