package com.example;

import java.lang.invoke.*;
import java.util.*;

/** Loops over numbers and collections, and try with finally. */
public class Counted {
    static MethodHandle e(Class<?> r, Class<?>... p) {
        return MethodHandles.empty(MethodType.methodType(r, p));
    }

    static MethodHandle[] c(MethodHandle... a) {
        return a;
    }

    interface A {
        Object r() throws Throwable;
    }

    static void t(String n, A a) {
        try {
            System.out.println(n + " " + a.r());
        } catch (Throwable x) {
            System.out.println(n + " ! " + x);
        }
    }

    static int cleanup(Exception x, int v, String s) {
        return x == null ? v + 1 : 7;
    }

    static int cleanupR(RuntimeException x, int v, String s) {
        return x == null ? v + 1 : 7;
    }

    static int boom(String s) throws Throwable {
        if (s.equals("err")) throw new Error("e");
        if (s.equals("io")) throw new java.io.IOException("io");
        if (s.equals("rt")) throw new IllegalStateException("rt");
        return 3;
    }

    public static void main(String[] args) throws Throwable {
        Class<?> I = int.class, V = void.class, S = String.class, B = boolean.class, L = long.class, D = double.class;
        MethodHandle yes = e(B);
        Class<?>[][] outs = {
            {
            }, {S}, {I}, {S, S}, {I, I, I}
        };
        for (Class<?>[] o : outs) {
            String n = Arrays.toString(o);
            MethodHandle[] none = c(null, null, null, null), vs = c(null, e(V)), ival = c(e(I, o)), lval = c(e(L, o)), stop = c(null, null, yes, e(S));
            t(n + "a", () -> MethodHandles.loop(vs, ival, stop).type());
            t(n + "b", () -> MethodHandles.loop(vs, ival, c(null, e(V), yes, e(S))).type());
            t(n + "c", () -> MethodHandles.loop(vs, vs, ival, c(null, e(V), yes, e(S))).type());
            t(n + "d", () -> MethodHandles.loop(ival, vs, lval, c(null, e(V), yes, e(S))).type());
            t(n + "e", () -> MethodHandles.loop(ival, lval, stop).type());
            t(n + "f", () -> MethodHandles.loop(ival, stop, lval).type());
            t(n + "g", () -> MethodHandles.loop(none, ival, c(e(V, o), e(V), yes, e(S))).type());
            t(n + "h", () -> MethodHandles.loop(stop, ival).type());
            t(n + "i", () -> MethodHandles.loop(stop, stop).type());
            t(n + "j", () -> MethodHandles.loop(stop, c(e(V, o)), c(e(I, o), e(I, I))).type());
            t(n + "k", () -> MethodHandles.loop(ival, ival, c(null, null, yes, e(S)), c(null, null, yes, e(L))).type());
            t(n + "l", () -> MethodHandles.loop(vs, ival).type());
            t(n + "m", () -> MethodHandles.loop(vs, vs, ival, c(null, null, yes, e(V))).invokeWithArguments(new Object[o.length]));
            t(n + "n", () -> MethodHandles.loop(c(null, null, null, e(I)), c(null, e(V)), c(e(I), e(I, I), e(B, I), e(I, I))).type());
        }
        Class<?>[] firsts = {
            Throwable.class, Exception.class, RuntimeException.class, Object.class, String.class, I, java.io.Serializable.class, Error.class, V.getClass()
        };
        for (Class<?> f : firsts) {
            t("tf " + f, () -> MethodHandles.tryFinally(e(I, S), e(I, f, I)).type());
            t("tv " + f, () -> MethodHandles.tryFinally(e(V, S), e(V, f)).type());
            t("ts " + f, () -> MethodHandles.tryFinally(e(I, S), e(I, f, L)).type());
        }
        t("t0", () -> MethodHandles.tryFinally(e(V, S), e(V)).type());
        t("t1", () -> MethodHandles.tryFinally(e(I, S), e(I, Exception.class)).type());
        t("t2", () -> MethodHandles.tryFinally(e(I, S), e(L, Exception.class, I)).type());
        t("t3", () -> MethodHandles.tryFinally(e(I, S), e(I, Exception.class, I, L)).type());
        t("t4", () -> MethodHandles.tryFinally(e(I, S), e(I, Exception.class, I, S, S)).type());
        MethodHandles.Lookup l = MethodHandles.lookup();
        MethodHandle b = l.findStatic(Counted.class, "boom", MethodType.methodType(I, S));
        for (String s : new String[] {"ok", "io", "rt", "err"}) for (String n : new String[] {"cleanup", "cleanupR"}) {
            MethodHandle h = l.findStatic(Counted.class, n, MethodType.methodType(I, n.equals("cleanup") ? Exception.class : RuntimeException.class, I, S));
            t("run " + n + " " + s, () -> (int) MethodHandles.tryFinally(b, h).invokeExact(s));
        }
        t("s1", () -> MethodHandles.tableSwitch(null, e(I, I)));
        t("s2", () -> MethodHandles.tableSwitch(e(I, I), e(I, I), null));
        t("s3", () -> MethodHandles.tableSwitch(null, (MethodHandle[]) null));
        t("m1", () -> MethodHandles.dropArgumentsToMatch(e(I, S), 0, null, 0));
        t("m2", () -> MethodHandles.dropArgumentsToMatch(null, 0, List.of(), 0));
        t("m3", () -> MethodHandles.dropArgumentsToMatch(e(I, S), 0, Arrays.asList(S, null), 0));
        t("m4", () -> MethodHandles.dropArgumentsToMatch(e(I, S), 5, null, 0));
        t("m5", () -> MethodHandles.dropArgumentsToMatch(e(I, S), 0, Arrays.asList(S, V), 0));
    }
}
