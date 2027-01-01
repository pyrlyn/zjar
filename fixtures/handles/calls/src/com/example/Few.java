package com.example;

import java.lang.invoke.*;

/** Calls with too few arguments for the last array. */
public class Few {
    interface A {
        Object r() throws Throwable;
    }

    static void t(A a) {
        try {
            System.out.println(a.r());
        } catch (Throwable x) {
            System.out.println(x + " / " + x.getCause());
        }
    }

    static String v(int a, int b, Object... c) {
        return a + " " + b + " " + c.length;
    }

    public static void main(String[] args) throws Throwable {
        MethodHandle h = MethodHandles.lookup().findStatic(Few.class, "v", MethodType.methodType(String.class, int.class, int.class, Object[].class));
        t(() -> h.asType(MethodType.methodType(String.class, int.class)));
        t(() -> h.asType(MethodType.methodType(String.class)));
        t(() -> (String) h.invoke(1));
        t(() -> h.invoke());
        t(() -> h.invokeWithArguments(1));
        t(() -> h.invokeWithArguments());
        t(() -> h.invokeWithArguments(1, 2));
        t(() -> h.invokeExact(1));
        t(() -> h.asType(MethodType.genericMethodType(1)));
    }
}
