package com.example;

import java.lang.invoke.*;
import java.util.*;

/** Values that invokeWithArguments converts. */
public class Values {
    interface Act {
        Object run() throws Throwable;
    }

    static void t(String n, Act c) {
        try {
            Object o = c.run();
            System.out.println(n + " " + String.valueOf(o).replaceAll("@[0-9a-f]+", "@") + (o == null || o instanceof MethodHandle ? "" : ":" + o.getClass().getSimpleName()));
        } catch (Throwable e) {
            System.out.println(n + " ! " + e);
        }
    }

    public static void main(String[] a) throws Throwable {
        for (Class<?> p : new Class<?>[] {int.class, long.class, double.class, boolean.class, char.class, byte.class}) {
            MethodHandle id = MethodHandles.identity(p);
            for (Object v : new Object[] {new java.math.BigInteger("77"), new java.util.concurrent.atomic.AtomicInteger(65), new int[0],
                    new java.math.BigDecimal("1.5")}) {
                t("as " + p + " " + v.getClass().getSimpleName(), () -> id.invoke(v));
                t("ex " + p + " " + v.getClass().getSimpleName(), () -> MethodHandles.explicitCastArguments(id, MethodType.methodType(Object.class,
                        Object.class)).invoke(v));
                t("co " + p + " " + v.getClass().getSimpleName(), () -> MethodHandles.constant(p, v));
            }
            t("void " + p, () -> id.invoke(null));
            t("voidx " + p, () -> MethodHandles.explicitCastArguments(id, MethodType.methodType(Object.class, Void.class)).invoke(null));
            t("num " + p, () -> id.asType(MethodType.methodType(Object.class, java.lang.constant.Constable.class)));
            t("big " + p, () -> id.asType(MethodType.methodType(Object.class, java.math.BigInteger.class)));
            t("bigx " + p, () -> MethodHandles.explicitCastArguments(id, MethodType.methodType(Object.class,
                    java.math.BigInteger.class)).invoke(new java.math.BigInteger("9")));
        }
        MethodHandle s = MethodHandles.identity(String.class);
        t("s", () -> s.invoke(new Object()));
        t("v", () -> s.asType(MethodType.methodType(Void.class, String.class)).invoke("a"));
        t("v", () -> MethodHandles.identity(Void.class).invoke("a"));
        t("v", () -> MethodHandles.identity(Void.class).asType(MethodType.methodType(int.class, Void.class)));
        t("arr", () -> MethodHandles.identity(int[].class).invoke((Object) new long[0]));
        t("arr", () -> MethodHandles.identity(Object[].class).invoke((Object) new String[] {"q"}));
        t("describe", () -> s.asType(null));
        t("eq", () -> s.equals(MethodHandles.identity(String.class)));
        t("eq", () -> MethodHandles.identity(int.class) == MethodHandles.identity(int.class));
        t("eq", () -> MethodHandles.zero(int.class) == MethodHandles.zero(int.class));
        t("refl", () -> MethodHandle.class.getMethod("invoke", Object[].class).invoke(s, (Object) new Object[] {"a"}));
        t("inv", () -> s.invokeWithArguments(new Object[] {"a", null}));
        t("inv", () -> s.invokeWithArguments(new ArrayList<>(List.of("a"))));
    }
}
