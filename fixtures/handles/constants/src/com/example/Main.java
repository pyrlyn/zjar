package com.example;

import java.lang.invoke.*;
import java.util.*;

/** The methods of ConstantBootstraps, called as methods. */
@SuppressWarnings({
    "unchecked","rawtypes"
}) public class Main {
    interface A {
        Object r() throws Throwable;
    }
    static int k;

    static void t(A a) {
        k++;
        try {
            System.out.println((k + " " + a.r()).replaceAll("@[0-9a-f]+", "@"));
        } catch (Throwable x) {
            System.out.print((k + " ! " + x).replaceAll("@[0-9a-f]+", "@"));
            for (Throwable c = x.getCause(); c != null; c = c.getCause()) System.out.print((" / " + c).replaceAll("@[0-9a-f]+", "@"));
            System.out.println();
        }
    }
    enum Color {
        RED {
        }, BLUE
    }
    public static final int N = 5;
    static final String TEXT = "text";
    static int count = 6;
    final int own = 1;
    static final Main SELF = new Main();
    static final Object ANY = "any";
    private static final long HID = 7;
    int field = 8;

    static int add(int a, int b) {
        return a + b;
    }

    static void nothing() {
    }

    static int fail() throws Exception {
        throw new java.io.IOException("f");
    }

    static long big(Object... a) {
        return a.length;
    }

    public static void main(String[] args) throws Throwable {
        MethodHandles.Lookup l = MethodHandles.lookup(), p = MethodHandles.publicLookup();
        Class v = VarHandle.class;
        t(() -> ConstantBootstraps.nullConstant(null, null, String.class));
        t(() -> ConstantBootstraps.nullConstant(null, null, int.class));
        t(() -> ConstantBootstraps.nullConstant(l, "x", null));
        for (String n : new String[] {"I", "J", "V", "Z", "B", "S", "C", "F", "D", "X", "", "II",
                "Ljava/lang/String;"}) t(() -> ConstantBootstraps.primitiveClass(null, n, Class.class));
        t(() -> ConstantBootstraps.primitiveClass(l, "I", Object.class));
        t(() -> ConstantBootstraps.primitiveClass(l, null, Class.class));
        t(() -> ConstantBootstraps.primitiveClass(l, "I", null));
        t(() -> ConstantBootstraps.primitiveClass(l, "X", Object.class));
        t(() -> ConstantBootstraps.enumConstant(l, "RED", Color.class));
        t(() -> ConstantBootstraps.enumConstant(l, "PINK", Color.class));
        t(() -> ConstantBootstraps.enumConstant(null, "RED", Color.class));
        t(() -> ConstantBootstraps.enumConstant(l, null, Color.class));
        t(() -> ConstantBootstraps.enumConstant(l, "RED", null));
        t(() -> ConstantBootstraps.enumConstant(p, "RED", Color.class));
        t(() -> ConstantBootstraps.enumConstant(l, "RED", (Class) String.class));
        t(() -> ConstantBootstraps.enumConstant(l, "RED", (Class) Color.RED.getClass()));
        t(() -> ConstantBootstraps.getStaticFinal(l, "N", int.class, Main.class));
        t(() -> ConstantBootstraps.getStaticFinal(l, "TEXT", String.class, Main.class));
        t(() -> ConstantBootstraps.getStaticFinal(l, "TEXT", Object.class, Main.class));
        t(() -> ConstantBootstraps.getStaticFinal(l, "count", int.class, Main.class));
        t(() -> ConstantBootstraps.getStaticFinal(l, "own", int.class, Main.class));
        t(() -> ConstantBootstraps.getStaticFinal(l, "none", int.class, Main.class));
        t(() -> ConstantBootstraps.getStaticFinal(p, "TEXT", String.class, Main.class));
        t(() -> ConstantBootstraps.getStaticFinal(p, "HID", long.class, Main.class));
        t(() -> ConstantBootstraps.getStaticFinal(p, "N", int.class, Main.class));
        t(() -> ConstantBootstraps.getStaticFinal(l, "ANY", Object.class, Main.class));
        t(() -> ConstantBootstraps.getStaticFinal(l, "N", long.class, Main.class));
        t(() -> ConstantBootstraps.getStaticFinal(null, "N", int.class, Main.class));
        t(() -> ConstantBootstraps.getStaticFinal(l, null, int.class, Main.class));
        t(() -> ConstantBootstraps.getStaticFinal(l, "N", null, Main.class));
        t(() -> ConstantBootstraps.getStaticFinal(l, "N", int.class, null));
        t(() -> ConstantBootstraps.getStaticFinal(l, "ROOT", java.util.Locale.class).hashCode());
        t(() -> ((Main) ConstantBootstraps.getStaticFinal(l, "SELF", Main.class)).field);
        t(() -> ConstantBootstraps.getStaticFinal(l, "x", null));
        t(() -> ConstantBootstraps.getStaticFinal(l, "BLUE", Color.class));
        t(() -> ConstantBootstraps.getStaticFinal(l, "x", int[].class));
        MethodHandle add = l.findStatic(Main.class, "add", MethodType.methodType(int.class, int.class, int.class)), no = l.findStatic(Main.class, "nothing",
                MethodType.methodType(void.class)), f = l.findStatic(Main.class, "fail", MethodType.methodType(int.class)), big = l.findStatic(Main.class, "big",
                        MethodType.methodType(long.class, Object[].class));
        t(() -> ConstantBootstraps.invoke(l, "x", int.class, add, 1, 2));
        t(() -> ConstantBootstraps.invoke(l, "x", long.class, add, 1, 2).getClass());
        t(() -> ConstantBootstraps.invoke(l, "x", String.class, add, 1, 2));
        t(() -> ConstantBootstraps.invoke(l, "x", Object.class, add, 1, 2));
        t(() -> ConstantBootstraps.invoke(l, "x", byte.class, add, 1, 2));
        t(() -> ConstantBootstraps.invoke(l, "x", int.class, add, 1));
        t(() -> ConstantBootstraps.invoke(l, "x", int.class, add, "1", 2));
        t(() -> ConstantBootstraps.invoke(l, "x", int.class, add, null, 2));
        t(() -> ConstantBootstraps.invoke(l, "x", Object.class, no));
        t(() -> ConstantBootstraps.invoke(l, "x", int.class, no));
        t(() -> ConstantBootstraps.invoke(l, "x", void.class, no));
        t(() -> ConstantBootstraps.invoke(l, "x", int.class, f));
        t(() -> ConstantBootstraps.invoke(l, "x", long.class, big, 1, 2, 3));
        t(() -> ConstantBootstraps.invoke(l, "x", long.class, big));
        t(() -> ConstantBootstraps.invoke(l, "x", double.class, big, "a"));
        t(() -> ConstantBootstraps.invoke(l, "x", Long.class, big, "a"));
        t(() -> ConstantBootstraps.invoke(l, "x", int.class, big, "a"));
        t(() -> ConstantBootstraps.invoke(null, null, int.class, add, 1, 2));
        t(() -> ConstantBootstraps.invoke(l, "x", null, add, 1, 2));
        t(() -> ConstantBootstraps.invoke(l, "x", int.class, null, 1, 2));
        t(() -> ConstantBootstraps.invoke(l, "x", int.class, add, (Object[]) null));
        t(() -> ConstantBootstraps.fieldVarHandle(l, "field", v, Main.class, int.class));
        t(() -> ConstantBootstraps.fieldVarHandle(l, "count", v, Main.class, int.class));
        t(() -> ConstantBootstraps.fieldVarHandle(l, "none", v, Main.class, int.class));
        t(() -> ConstantBootstraps.fieldVarHandle(l, "field", (Class) String.class, Main.class, int.class));
        t(() -> ConstantBootstraps.fieldVarHandle(p, "field", v, Main.class, int.class));
        t(() -> ConstantBootstraps.fieldVarHandle(null, "field", v, Main.class, int.class));
        t(() -> ConstantBootstraps.fieldVarHandle(l, null, v, Main.class, int.class));
        t(() -> ConstantBootstraps.fieldVarHandle(l, "field", null, Main.class, int.class));
        t(() -> ConstantBootstraps.fieldVarHandle(l, "field", v, null, int.class));
        t(() -> ConstantBootstraps.fieldVarHandle(l, "field", v, Main.class, null));
        t(() -> ConstantBootstraps.staticFieldVarHandle(l, "count", v, Main.class, int.class));
        t(() -> ConstantBootstraps.staticFieldVarHandle(l, "field", v, Main.class, int.class));
        t(() -> ConstantBootstraps.staticFieldVarHandle(l, "none", v, Main.class, int.class));
        t(() -> ConstantBootstraps.staticFieldVarHandle(p, "HID", v, Main.class, long.class));
        t(() -> ConstantBootstraps.staticFieldVarHandle(l, "count", (Class) String.class, Main.class, int.class));
        t(() -> ConstantBootstraps.staticFieldVarHandle(null, "count", v, Main.class, int.class));
        t(() -> ConstantBootstraps.staticFieldVarHandle(l, "count", null, Main.class, int.class));
        t(() -> ConstantBootstraps.arrayVarHandle(l, "x", v, int[].class));
        t(() -> ConstantBootstraps.arrayVarHandle(null, null, v, int[].class));
        t(() -> ConstantBootstraps.arrayVarHandle(l, "x", v, int.class));
        t(() -> ConstantBootstraps.arrayVarHandle(l, "x", (Class) String.class, int[].class));
        t(() -> ConstantBootstraps.arrayVarHandle(l, "x", null, int[].class));
        t(() -> ConstantBootstraps.arrayVarHandle(l, "x", v, null));
        t(() -> ConstantBootstraps.arrayVarHandle(p, "x", v, Color[].class));
        Object[] values = {
            null, 300, 65.9, 'a', true, 1L << 40, "s", new int[0], (byte) -1, 2.5f, (short) 9
        };
        Class<?>[] types = {
            int.class, byte.class, boolean.class, char.class, long.class, double.class, float.class, short.class, void.class, String.class, Object.class,
                    Integer.class, Number.class, int[].class, Object[].class, Long.class
        };
        for (Object o : values) for (Class<?> c : types) t(() -> {
            Object r = ConstantBootstraps.explicitCast(l, "x", c, o);
            return r == null || r.getClass().isArray() ? r == null : r.getClass().getSimpleName() + " " + r;
        });
        t(() -> ConstantBootstraps.explicitCast(null, null, int.class, 1));
        t(() -> ConstantBootstraps.explicitCast(l, "x", null, 1));
    }
}
