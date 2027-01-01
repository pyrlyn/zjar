package com.example;

import java.lang.invoke.*;
import java.lang.invoke.VarHandle.AccessMode;
import java.nio.*;
import java.util.*;

/** Handles of variables with all kinds of access. */
public class Main {
    interface Act {
        Object run() throws Throwable;
    }

    static void t(String n, Act c) {
        String s;
        try {
            Object o = c.run();
            s = n + " " + (o instanceof Object[] a ? Arrays.deepToString(a) : o instanceof byte[] b ? Arrays.toString(b) : o instanceof int[] b ? Arrays.toString(b) : o == null ? "null" : o + ":" + (o instanceof MethodHandle ? "" : o.getClass().getSimpleName()));
        } catch (Throwable e) {
            s = n + " ! " + e + (e.getCause() != null ? " / " + e.getCause() : "");
        }
        System.out.println(s.replaceAll("@[0-9a-f]+", "@"));
    }
    int i = 1;
    long j = 2;
    String s = "s";
    boolean z;
    byte b = 3;
    char c = 'c';
    short h = 4;
    float f = 1.5f;
    double d = 2.5;
    final int fin = 8;
    static int st = 9;
    static final String sf = "sf";
    volatile Object o;
    static long sj;

    static class Sub extends Main {
    }

    static VarHandle of(String n, Class<?> c) {
        try {
            return MethodHandles.lookup().findVarHandle(Main.class, n, c);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
    static final VarHandle I = of("i", int.class), J = of("j", long.class), S = of("s", String.class), Z = of("z", boolean.class), B = of("b", byte.class),
            C = of("c", char.class), H = of("h", short.class), F = of("f", float.class), D = of("d", double.class), FIN = of("fin", int.class), O = of("o",
                    Object.class), IA = MethodHandles.arrayElementVarHandle(int[].class), SA = MethodHandles.arrayElementVarHandle(String[].class);

    public static void main(String[] a) throws Throwable {
        Places.main(a);
        Main v = new Main();
        MethodHandles.Lookup l = MethodHandles.lookup();
        VarHandle ST = l.findStaticVarHandle(Main.class, "st", int.class), SF = l.findStaticVarHandle(Main.class, "sf", String.class);
        t("get", () -> (int) I.get(v));
        t("get", () -> I.get(v));
        t("get", () -> (long) I.get(v));
        t("get", () -> (String) I.get(v));
        t("get", () -> (short) I.get(v));
        t("get", () -> I.get());
        t("get", () -> I.get(v, 1));
        t("get", () -> I.get("x"));
        t("get", () -> I.get((Object) "x"));
        t("get", () -> I.get((Main) null));
        t("get", () -> I.get(new Sub()));
        t("get", () -> ST.get());
        t("get", () -> SF.get());
        t("get", () -> S.get(v));
        t("get", () -> (CharSequence) S.get(v));
        t("get", () -> (Integer) S.get(v));
        t("get", () -> {
            I.get(v);
            return 1;
        });
        t("set", () -> {
            I.set(v, 5);
            return v.i;
        });
        t("set", () -> {
            I.set(v, (byte) 6);
            return v.i;
        });
        t("set", () -> {
            I.set(v, 6L);
            return v.i;
        });
        t("set", () -> {
            I.set(v, (Object) 7);
            return v.i;
        });
        t("set", () -> {
            I.set(v, "x");
            return v.i;
        });
        t("set", () -> {
            S.set(v, "n");
            return v.s;
        });
        t("set", () -> {
            S.set(v, (Object) 1);
            return v.s;
        });
        t("set", () -> {
            S.set(v, null);
            return v.s;
        });
        t("set", () -> {
            FIN.set(v, 1);
            return 1;
        });
        t("set", () -> {
            SF.set("q");
            return 1;
        });
        t("set", () -> {
            ST.setVolatile(3);
            return st;
        });
        t("set", () -> {
            J.setRelease(v, 3);
            return v.j;
        });
        t("set", () -> {
            Z.setOpaque(v, true);
            return v.z;
        });
        t("set", () -> I.getVolatile(v) + " " + I.getAcquire(v) + " " + I.getOpaque(v));
        t("cas", () -> I.compareAndSet(v, 7, 8));
        t("cas", () -> I.compareAndSet(v, 7, 9) + " " + v.i);
        t("cas", () -> (int) I.compareAndExchange(v, 8, 10));
        t("cas", () -> (int) I.compareAndExchange(v, 8, 11));
        t("cas", () -> I.weakCompareAndSet(v, 10, 12) + " " + I.weakCompareAndSetPlain(v, 12, 13) + I.weakCompareAndSetAcquire(v, 13, 14)
                + I.weakCompareAndSetRelease(v, 14, 15));
        t("cas", () -> (Object) I.compareAndSet(v, 1, 2));
        t("cas", () -> {
            I.compareAndSet(v, 15, 16);
            return v.i;
        });
        t("cas", () -> I.compareAndSet(v, 1));
        t("cas", () -> {
            v.s = "a";
            return S.compareAndSet(v, "a", "b") + v.s;
        });
        t("cas", () -> S.compareAndSet(v, new String("b"), "c") + v.s);
        t("cas", () -> {
            O.set(v, 1000);
            return O.compareAndSet(v, 1000, 1) + "" + v.o;
        });
        t("cas", () -> F.compareAndSet(v, 1.5f, 0f) + "" + v.f);
        t("cas", () -> {
            v.f = Float.NaN;
            return F.compareAndSet(v, Float.NaN, 0f) + "" + F.compareAndSet(v, -0f, 1f) + v.f;
        });
        t("cas", () -> D.compareAndExchange(v, 2.5, 3.5));
        t("cas", () -> Z.compareAndSet(v, true, false) + "" + v.z);
        t("cas", () -> FIN.compareAndSet(v, 8, 9));
        t("cas", () -> B.compareAndExchangeAcquire(v, (byte) 3, (byte) 4) + "" + C.compareAndExchangeRelease(v, 'c', 'd') + v.b + v.c);
        t("add", () -> (int) I.getAndAdd(v, 4) + " " + v.i);
        t("add", () -> J.getAndAddAcquire(v, 4) + " " + J.getAndAddRelease(v, -1L) + " " + v.j);
        t("add", () -> B.getAndAdd(v, (byte) 127) + " " + v.b);
        t("add", () -> C.getAndAdd(v, (char) 2) + " " + v.c);
        t("add", () -> H.getAndAdd(v, (short) 32767) + " " + v.h);
        t("add", () -> {
            v.f = 1;
            return F.getAndAdd(v, 2f) + " " + v.f;
        });
        t("add", () -> D.getAndAdd(v, 2) + " " + v.d);
        t("add", () -> Z.getAndAdd(v, true));
        t("add", () -> S.getAndAdd(v, "x"));
        t("add", () -> I.getAndSet(v, 7) + " " + I.getAndSetAcquire(v, 8) + I.getAndSetRelease(v, 9) + S.getAndSet(v, "set") + v.s);
        t("bit", () -> I.getAndBitwiseOr(v, 6) + " " + I.getAndBitwiseAnd(v, 13) + " " + I.getAndBitwiseXor(v, 5) + " " + v.i);
        t("bit", () -> Z.getAndBitwiseOr(v, true) + " " + Z.getAndBitwiseXor(v, true) + " " + Z.getAndBitwiseAnd(v, true) + v.z);
        t("bit", () -> F.getAndBitwiseOr(v, 1f));
        t("bit", () -> J.getAndBitwiseOrAcquire(v, 1L) + " " + J.getAndBitwiseXorRelease(v, 1L) + " " + B.getAndBitwiseAndAcquire(v, (byte) 1)
                + C.getAndBitwiseXor(v, 'a') + H.getAndBitwiseOr(v, (short) 1));
        int[] ia = {
            1, 2, 3
        };
        String[] sa = {
            "a", null
        };
        t("arr", () -> IA.get(ia, 1) + " " + IA.getAndAdd(ia, 1, 5) + IA.compareAndSet(ia, 1, 7, 8) + Arrays.toString(ia));
        t("arr", () -> IA.get(ia, 3));
        t("arr", () -> IA.get(ia, -1));
        t("arr", () -> IA.get((int[]) null, 0));
        t("arr", () -> {
            SA.set(sa, 1, "z");
            return sa;
        });
        t("arr", () -> {
            MethodHandles.arrayElementVarHandle(Object[].class).set((Object[]) sa, 1, (Object) 1);
            return sa;
        });
        t("arr", () -> IA + " " + IA.coordinateTypes() + IA.varType());
        t("arr", () -> MethodHandles.arrayElementVarHandle(int.class));
        t("arr", () -> MethodHandles.arrayElementVarHandle(null));
        t("arr", () -> IA.get(new long[1], 0));
        t("arr", () -> IA.get(ia, 1L));
        t("arr", () -> MethodHandles.arrayElementVarHandle(Object[].class).get(sa, 0));
        t("arr", () -> MethodHandles.arrayElementVarHandle(Object[].class).compareAndSet((Object[]) sa, 0, (Object) "a", (Object) 1));
        for (ByteOrder bo : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN}) {
            VarHandle x = MethodHandles.byteArrayViewVarHandle(int[].class, bo), y = MethodHandles.byteArrayViewVarHandle(long[].class, bo),
                    q = MethodHandles.byteArrayViewVarHandle(short[].class, bo), w = MethodHandles.byteArrayViewVarHandle(double[].class, bo),
                            k = MethodHandles.byteArrayViewVarHandle(char[].class, bo), g = MethodHandles.byteArrayViewVarHandle(float[].class, bo);
            byte[] m = new byte[24];
            for (int i = 0; i < 24; i++) m[i] = (byte) (i * 37);
            t("view", () -> x.get(m, 1) + " " + y.get(m, 3) + " " + q.get(m, 5) + " " + w.get(m, 7) + " " + (int) (char) k.get(m, 9) + " " + g.get(m, 11));
            t("view", () -> {
                x.set(m, 3, 0x01020304);
                y.set(m, 9, 0x0102030405060708L);
                q.set(m, 0, (short) 0x0a0b);
                return m;
            });
            t("view", () -> x.get(m, 21));
            t("view", () -> x.get(m, -1));
            t("view", () -> x.get((byte[]) null, 0));
            t("view", () -> x.getVolatile(m, 4) + " ");
            t("view", () -> x.getAndAdd(m, 16, 5) + " " + x.get(m, 16));
            t("view", () -> x.compareAndSet(m, 16, 1, 5));
            t("view", () -> q.compareAndSet(m, 16, (short) 1, (short) 5));
            t("view", () -> w.compareAndExchange(m, 16, 1.0, 5.0));
            t("view", () -> w.getAndAdd(m, 16, 5.0));
            t("view", () -> x.getVolatile(m, 1));
            t("view", () -> x + "");
            VarHandle bb = MethodHandles.byteBufferViewVarHandle(int[].class, bo);
            ByteBuffer hb = ByteBuffer.wrap(m.clone()), db = ByteBuffer.allocateDirect(24).put(m);
            t("buf", () -> bb.get(hb, 1) + " " + bb.get(db, 1));
            t("buf", () -> {
                bb.set(hb, 0, 5);
                bb.set(db, 8, 6);
                return hb.get(0) + " " + hb.get(3) + " " + db.get(8) + " " + db.get(11);
            });
            t("buf", () -> bb.get(hb, 22));
            t("buf", () -> bb.get(hb.asReadOnlyBuffer(), 0));
            t("buf", () -> {
                bb.set(hb.asReadOnlyBuffer(), 0, 1);
                return 1;
            });
            t("buf", () -> bb.getVolatile(db, 8) + " " + bb.getAndAdd(db, 8, 3) + " " + bb.getVolatile(db, 8));
            t("buf", () -> bb.getVolatile(hb, 8));
            t("buf", () -> bb + "");
            t("buf", () -> bb.get((ByteBuffer) null, 0));
        }
        t("view", () -> MethodHandles.byteArrayViewVarHandle(byte[].class, ByteOrder.BIG_ENDIAN));
        t("view", () -> MethodHandles.byteArrayViewVarHandle(boolean[].class, ByteOrder.BIG_ENDIAN));
        t("view", () -> MethodHandles.byteArrayViewVarHandle(int.class, ByteOrder.BIG_ENDIAN));
        t("view", () -> MethodHandles.byteArrayViewVarHandle(String[].class, ByteOrder.BIG_ENDIAN));
        t("view", () -> MethodHandles.byteArrayViewVarHandle(int[].class, null));
        t("view", () -> MethodHandles.byteBufferViewVarHandle(byte[].class, ByteOrder.BIG_ENDIAN));
        VarHandle bv = MethodHandles.byteArrayViewVarHandle(short[].class, ByteOrder.BIG_ENDIAN);
        for (AccessMode m : AccessMode.values()) t("mode", () -> m + " " + m.methodName() + " " + AccessMode.valueFromMethodName(m.methodName()) + " "
                + I.accessModeType(m) + " " + I.isAccessModeSupported(m) + FIN.isAccessModeSupported(m) + S.isAccessModeSupported(m) + Z.isAccessModeSupported(m)
                        + F.isAccessModeSupported(m) + IA.isAccessModeSupported(m) + SA.isAccessModeSupported(m) + bv.isAccessModeSupported(m)
                                + H.isAccessModeSupported(m) + MethodHandles.byteArrayViewVarHandle(double[].class, ByteOrder.BIG_ENDIAN).isAccessModeSupported(m)
                                        + " " + IA.accessModeType(m));
        t("mode", () -> AccessMode.valueFromMethodName("foo"));
        t("mode", () -> I.accessModeType(null));
        t("mh", () -> I.toMethodHandle(AccessMode.GET).invoke(v));
        t("mh", () -> I.toMethodHandle(AccessMode.GET) + " " + I.toMethodHandle(AccessMode.COMPARE_AND_SET));
        t("mh", () -> FIN.toMethodHandle(AccessMode.SET));
        t("mh", () -> FIN.toMethodHandle(AccessMode.SET).invoke(v, 1));
        t("mh", () -> MethodHandles.varHandleInvoker(AccessMode.GET, MethodType.methodType(long.class, Main.class)).invoke(I, v));
        t("mh", () -> MethodHandles.varHandleExactInvoker(AccessMode.GET, MethodType.methodType(long.class, Main.class)).invoke(I, v));
        t("mh", () -> MethodHandles.varHandleExactInvoker(AccessMode.GET, MethodType.methodType(int.class, Main.class)).invoke(I, v));
        t("mh", () -> MethodHandles.varHandleExactInvoker(AccessMode.GET, MethodType.methodType(int.class, Main.class)).type());
        VarHandle ex = I.withInvokeExactBehavior();
        t("exact", () -> ex.hasInvokeExactBehavior() + " " + I.hasInvokeExactBehavior() + (ex.withInvokeExactBehavior() == ex) + (I.withInvokeBehavior() == I));
        t("exact", () -> (int) ex.get(v));
        t("exact", () -> (long) ex.get(v));
        t("exact", () -> ex.get(v));
        t("exact", () -> {
            ex.set(v, (short) 1);
            return 1;
        });
        t("exact", () -> (int) ex.withInvokeBehavior().get((Object) v));
        t("exact", () -> {
            FIN.withInvokeExactBehavior().set(v, 1);
            return 1;
        });
        t("exact", () -> {
            FIN.withInvokeExactBehavior().set(v, 1L);
            return 1;
        });
        t("exact", () -> {
            FIN.set(v, "x");
            return 1;
        });
        VarHandle n = null;
        t("npe", () -> (int) n.get(v));
        t("npe", () -> n.compareAndSet(v, 1, 2));
        VarHandle.fullFence();
        VarHandle.acquireFence();
        VarHandle.releaseFence();
        VarHandle.loadLoadFence();
        VarHandle.storeStoreFence();
        t("vt", () -> I.varType() + " " + S.varType() + " " + I.coordinateTypes() + ST.coordinateTypes());
        t("eq", () -> I.equals(of("i", int.class)) + " " + I.equals(I) + (I.hashCode() == I.hashCode()));
    }
}
