package com.example;

import java.lang.invoke.*;
import java.util.*;

/** The method clone of arrays. */
public class Copies implements Cloneable {
    interface A {
        Object r() throws Throwable;
    }

    static void t(String n, A a) {
        try {
            System.out.println(n + " " + a.r());
        } catch (Throwable x) {
            System.out.println(n + " ! " + x + " / " + x.getCause());
        }
    }

    public static void main(String[] args) throws Throwable {
        MethodType m = MethodType.methodType(Object.class);
        MethodHandles.Lookup l = MethodHandles.lookup(), p = MethodHandles.publicLookup();
        for (Class<?> c : new Class<?>[] {int[].class, String[].class, int[][].class}) {
            t("v", () -> l.findVirtual(c, "clone", m));
            t("p", () -> p.findVirtual(c, "clone", m));
            t("i", () -> l.in(String.class).findVirtual(c, "clone", m));
            t("d", () -> l.dropLookupMode(2).findVirtual(c, "clone", m));
            t("d4", () -> l.dropLookupMode(8).findVirtual(c, "clone", m));
            t("x", () -> l.findVirtual(c, "length", MethodType.methodType(int.class)));
        }
        t("n", () -> l.findVirtual(int[].class, "clone", m).invoke(new int[1]));
        t("n", () -> l.findVirtual(int[].class, "clone", m).invoke((Object) null));
    }
}
