package com.example;

import java.lang.invoke.*;
import java.util.*;

/** Calls of invoke and invokeExact as javac writes them. */
public class Main {
    interface Act {
        Object run() throws Throwable;
    }

    static void t(String n, Act c) {
        try {
            Object o = c.run();
            System.out.println(n + " " + (o instanceof MethodHandle h ? h.type() : o));
        } catch (Throwable e) {
            System.out.println(n + " ! " + e);
        }
    }

    static MethodType mt(Class<?> r, Class<?>... p) {
        return MethodType.methodType(r, p);
    }

    static String log(String s) {
        System.out.print(s + ";");
        return s;
    }

    static MethodHandle e(Class<?> r, Class<?>... p) {
        return MethodHandles.empty(mt(r, p));
    }

    static MethodHandle[] c(MethodHandle... h) {
        return h;
    }

    static MethodHandle yes(Class<?>... p) {
        return MethodHandles.dropArguments(MethodHandles.constant(boolean.class, true), 0, p);
    }

    static MethodHandle no(Class<?>... p) {
        return MethodHandles.dropArguments(MethodHandles.constant(boolean.class, false), 0, p);
    }

    public static void main(String[] a) throws Throwable {
        Class<?> I = int.class, S = String.class, V = void.class, B = boolean.class, L = long.class, IT = Iterable.class, IR = Iterator.class, LI = List.class;
        t("l1", () -> MethodHandles.loop(c(e(I, S), e(I, I, S), no(I, S), e(S, I, S))));
        t("l2", () -> MethodHandles.loop(c(e(I, S), e(I, I, L), no(I, S), e(S, I, S))));
        t("l3", () -> MethodHandles.loop(c(e(I, S, L), e(I, I, S), no(I), e(S, I))));
        t("l4", () -> MethodHandles.loop(c(e(I, L), e(I, I, S), no(I), e(S, I))));
        t("l5", () -> MethodHandles.loop(c(e(I), e(I, L), no(I), e(S, I))));
        t("l6", () -> MethodHandles.loop(c(e(I), e(I, I), e(I, I), e(S, I))));
        t("l7", () -> MethodHandles.loop(c(e(I), e(I, I), no(I), e(S, I)), c(null, null, no(I), e(I, I))));
        t("l8", () -> MethodHandles.loop(c(e(I), e(I, I), no(I)), c(null, null, no(I), e(I, I))));
        t("l9", () -> MethodHandles.loop(c(e(I), e(I, I)), c(e(S), e(S, I, S)), c(null, null, no(I, S), e(S, I, S))));
        t("l10", () -> MethodHandles.loop(c(e(I), e(I, I)), c(e(V), e(V, I)), c(null, null, no(I), e(S, I))));
        t("l11", () -> MethodHandles.loop(c(null, null, null, null), c(null, null, no(), e(S))));
        t("l12", () -> MethodHandles.loop(c(), c(null, null, no(), e(S))));
        t("l13", () -> MethodHandles.loop(c(null, null, no(), e(V))));
        t("l14", () -> MethodHandles.loop(c(null, null, no())));
        t("l15", () -> MethodHandles.loop(c(e(I)), c(null, null, no(I), MethodHandles.identity(I))).invoke());
        t("l16", () -> MethodHandles.loop(c(null, e(I)), c(null, null, no(), MethodHandles.identity(I))).invoke());
        t("l17", () -> MethodHandles.loop(c(e(I, S, L)), c(null, null, no(), null)));
        t("l18", () -> MethodHandles.loop(c(null, null, no(), e(S)), null));
        t("l19", () -> MethodHandles.loop(c(e(I, S), e(I, I, S, L), no(I, S), e(S, I, S))));
        t("l20", () -> MethodHandles.loop(c(e(I, S, L), e(I, I, S, L, B), no(I, S), e(S, I, S))));
        t("l21", () -> MethodHandles.loop(c(e(I), e(L)), c(e(S), e(I)), c(null, null, no())));
        t("l22", () -> MethodHandles.loop(c(null, null, e(S)), c(null, null, e(S), e(S))));
        t("l23", () -> MethodHandles.loop(c(null, null, null, e(S)), c(null, null, no(), e(I))));
        t("l24", () -> MethodHandles.loop(c(null, e(I, I, S), no(S), null)));
        t("w1", () -> MethodHandles.whileLoop(e(I, S), no(I, S), e(I, I, S)));
        t("w2", () -> MethodHandles.whileLoop(e(I, S), no(I, L), e(I, I, S)));
        t("w3", () -> MethodHandles.whileLoop(e(I, L), no(I, S), e(I, I, S)));
        t("w4", () -> MethodHandles.whileLoop(e(I), e(I, I), e(I, I)));
        t("w5", () -> MethodHandles.whileLoop(e(I), no(I), e(I, S)));
        t("w6", () -> MethodHandles.whileLoop(e(I), no(I), e(I)));
        t("w7", () -> MethodHandles.whileLoop(e(V), no(S), e(V, S)));
        t("w8", () -> MethodHandles.whileLoop(e(V, S), no(), e(V)));
        t("w9", () -> MethodHandles.whileLoop(null, no(), e(V, S)));
        t("w10", () -> MethodHandles.whileLoop(null, no(I, S), e(I, I)));
        t("w11", () -> MethodHandles.whileLoop(e(I, S), no(I), e(I, I)));
        t("w12", () -> MethodHandles.whileLoop(e(S), no(I), e(I, I)));
        t("w13", () -> MethodHandles.doWhileLoop(e(S), e(I, I), no(I)));
        t("w14", () -> MethodHandles.doWhileLoop(e(I), e(I, I), no(L)));
        t("w15", () -> MethodHandles.doWhileLoop(e(I), null, no(L)));
        t("w16", () -> MethodHandles.doWhileLoop(e(I), e(I, I), null));
        t("w17", () -> MethodHandles.doWhileLoop(null, e(V), e(I)));
        t("c1", () -> MethodHandles.countedLoop(e(I), e(S), e(S, S, I)));
        t("c2", () -> MethodHandles.countedLoop(e(L), e(S), e(S, S, I)));
        t("c3", () -> MethodHandles.countedLoop(e(I), e(S), e(S, S, L)));
        t("c4", () -> MethodHandles.countedLoop(e(I), e(S), e(S, S)));
        t("c5", () -> MethodHandles.countedLoop(e(I), e(S), e(S)));
        t("c6", () -> MethodHandles.countedLoop(e(I), e(S), e(I, I, I)));
        t("c7", () -> MethodHandles.countedLoop(e(I, S), e(S, S), e(S, S, I)));
        t("c8", () -> MethodHandles.countedLoop(e(I, S), e(S, L), e(S, S, I)));
        t("c9", () -> MethodHandles.countedLoop(e(I, S), e(S, S), e(S, S, I, S)));
        t("c10", () -> MethodHandles.countedLoop(e(I, L), e(S, S), e(S, S, I, S)));
        t("c11", () -> MethodHandles.countedLoop(e(I, S, L), e(S, S), e(S, S, I, S)));
        t("c12", () -> MethodHandles.countedLoop(e(I), e(I, L), e(S), e(S, S, I)));
        t("c13", () -> MethodHandles.countedLoop(e(I), e(L), e(S), e(S, S, I)));
        t("c14", () -> MethodHandles.countedLoop(null, null, e(V, I)));
        t("c15", () -> MethodHandles.countedLoop(e(I), null, null));
        t("c16", () -> MethodHandles.countedLoop(e(I), null, e(V)));
        t("c17", () -> MethodHandles.countedLoop(e(I), null, e(S, S, I)));
        t("c18", () -> MethodHandles.countedLoop(e(I), null, e(S, I)));
        t("c19", () -> MethodHandles.countedLoop(e(I), e(V), e(V, I, S)));
        t("c20", () -> MethodHandles.countedLoop(e(I), e(I), null, null));
        t("c21", () -> MethodHandles.countedLoop(e(I), e(S, B), e(S, S, I)));
        t("i1", () -> MethodHandles.iteratedLoop(null, null, e(V, S)));
        t("i2", () -> MethodHandles.iteratedLoop(null, null, e(V, S, LI)));
        t("i3", () -> MethodHandles.iteratedLoop(null, null, e(V, S, S)));
        t("i4", () -> MethodHandles.iteratedLoop(null, null, e(V)));
        t("i5", () -> MethodHandles.iteratedLoop(null, null, null));
        t("i6", () -> MethodHandles.iteratedLoop(e(IR, S), null, e(V, S, S)));
        t("i7", () -> MethodHandles.iteratedLoop(e(IR, S), null, e(V, S)));
        t("i8", () -> MethodHandles.iteratedLoop(e(S, S), null, e(V, S)));
        t("i9", () -> MethodHandles.iteratedLoop(e(IR, L), null, e(V, S, S)));
        t("i10", () -> MethodHandles.iteratedLoop(null, e(I, IT), e(I, I, S)));
        t("i11", () -> MethodHandles.iteratedLoop(null, e(I, LI), e(I, I, S)));
        t("i12", () -> MethodHandles.iteratedLoop(null, e(I, S), e(I, I, S)));
        t("i13", () -> MethodHandles.iteratedLoop(null, e(I), e(I, I, S)));
        t("i14", () -> MethodHandles.iteratedLoop(null, e(I), e(I, I, I)).invoke(List.of(1)));
        t("i15", () -> MethodHandles.iteratedLoop(null, e(I), e(I, I, I)).invoke(List.of("a")));
        t("i16", () -> MethodHandles.iteratedLoop(null, e(S), e(I, I, I)));
        t("i17", () -> MethodHandles.iteratedLoop(null, null, e(I, I)));
        t("i18", () -> MethodHandles.iteratedLoop(e(ArrayList.class, S), null, e(V, S, S)));
        t("i19", () -> MethodHandles.iteratedLoop(null, null, e(V, S, IT)).invoke(null));
        t("i20", () -> MethodHandles.iteratedLoop(null, null, e(V, S, LI, I)));
        t("i21", () -> MethodHandles.iteratedLoop(null, null, e(V, S, Object.class)));
        t("f1", () -> MethodHandles.tryFinally(e(I, S, L), e(I, Throwable.class, I, S, L)));
        t("f2", () -> MethodHandles.tryFinally(e(I, S, L), e(I, Throwable.class, I, S)));
        t("f3", () -> MethodHandles.tryFinally(e(I, S), e(I, Throwable.class, I, S, L)));
        t("f4", () -> MethodHandles.tryFinally(e(I, S), e(I, Throwable.class, L)));
        t("f5", () -> MethodHandles.tryFinally(e(I, S), e(I, Throwable.class)));
        t("f6", () -> MethodHandles.tryFinally(e(I, S), e(I, Exception.class, I)));
        t("f7", () -> MethodHandles.tryFinally(e(I, S), e(I)));
        t("f8", () -> MethodHandles.tryFinally(e(I, S), e(I, Throwable.class, I, L)));
        t("f9", () -> MethodHandles.tryFinally(e(V, S), e(V, Throwable.class, L)));
        t("f10", () -> MethodHandles.tryFinally(null, e(V, Throwable.class, L)));
        t("f11", () -> MethodHandles.tryFinally(e(V), null));
        t("f12", () -> MethodHandles.tryFinally(e(V), e(V)));
        t("f13", () -> MethodHandles.tryFinally(e(I, S), e(I, Object.class, I)));
        t("g1", () -> MethodHandles.guardWithTest(no(), e(I, S), e(I, S)));
        t("g2", () -> MethodHandles.guardWithTest(no(S, L), e(I, S), e(I, S)));
        t("g3", () -> MethodHandles.guardWithTest(no(S), null, e(I, S)));
        t("g4", () -> MethodHandles.guardWithTest(no(S), e(I, S), null));
        t("x1", () -> MethodHandles.catchException(e(I, S), Exception.class, e(I)));
        t("x2", () -> MethodHandles.catchException(e(I, S), Exception.class, e(I, Exception.class, L)));
        t("x3", () -> MethodHandles.catchException(e(I, S), Exception.class, e(L, Exception.class)));
        t("x4", () -> MethodHandles.catchException(e(I, S), Exception.class, e(I, Exception.class, S, S)));
        t("x5", () -> MethodHandles.catchException(e(I, S), Exception.class, e(I, Object.class, S)));
        t("x6", () -> MethodHandles.catchException(null, Exception.class, e(I, Object.class, S)));
        t("x7", () -> MethodHandles.catchException(e(I, S), Exception.class, null));
        t("x8", () -> MethodHandles.catchException(e(I, S), (Class) String.class, e(I, String.class)));
        t("s1", () -> MethodHandles.tableSwitch(e(I, I, S), e(I, I, S), e(I, I, L)));
        t("s2", () -> MethodHandles.tableSwitch(e(I), e(I)));
        t("s3", () -> MethodHandles.tableSwitch(e(I, I), (MethodHandle[]) null));
        t("s4", () -> MethodHandles.tableSwitch(e(I, L), e(I, L)));
        t("s5", () -> MethodHandles.tableSwitch(e(I, I), e(I, I), null));
        t("t1", () -> MethodHandles.throwException(null, Exception.class));
        t("t2", () -> MethodHandles.throwException(I, null));
        t("t3", () -> MethodHandles.throwException(I, (Class) Object.class));
        t("p1", () -> MethodHandles.permuteArguments(null, mt(V)));
        t("p2", () -> MethodHandles.permuteArguments(e(V), null));
        t("p3", () -> MethodHandles.permuteArguments(e(V, S), mt(V), 0));
        t("p4", () -> MethodHandles.permuteArguments(e(V, S), mt(V, S, L)));
        t("o1", () -> MethodHandles.foldArguments(e(I, S), e(V, S, S)));
        t("o2", () -> MethodHandles.foldArguments(e(I, S), 1, e(V)));
        t("o3", () -> MethodHandles.foldArguments(e(I, S), 1, e(I)));
        t("o4", () -> MethodHandles.foldArguments(e(I, S), -1, e(V)));
        t("o5", () -> MethodHandles.foldArguments(e(I, S), null));
        t("o6", () -> MethodHandles.foldArguments(null, e(I)));
        t("o7", () -> MethodHandles.foldArguments(e(I, S), 0, e(S, L)));
        t("o8", () -> MethodHandles.foldArguments(e(I, S, L), 0, e(S, L)));
        t("a1", () -> MethodHandles.collectArguments(e(I, S), 0, null));
        t("a2", () -> MethodHandles.collectArguments(null, 0, e(S)));
        t("a3", () -> MethodHandles.collectArguments(e(I, S), -1, e(S)));
        t("a4", () -> MethodHandles.collectArguments(e(I, S), -1, e(V)));
        t("a5", () -> MethodHandles.filterReturnValue(e(I, S), null));
        t("a6", () -> MethodHandles.filterReturnValue(null, e(I)));
        t("a7", () -> MethodHandles.filterReturnValue(e(I, S), e(I, I, I)));
        t("a8", () -> MethodHandles.filterReturnValue(e(V, S), e(I, I)));
        t("a9", () -> MethodHandles.filterArguments(null, 0));
        t("m1", () -> MethodHandles.dropArgumentsToMatch(e(I, S), 0, null, 0));
        t("m2", () -> MethodHandles.dropArgumentsToMatch(null, 0, List.of(S), 0));
        t("m3", () -> MethodHandles.dropArgumentsToMatch(e(I, S), -1, List.of(S), 0));
        t("m4", () -> MethodHandles.dropArgumentsToMatch(e(I, S), 0, List.of(S), -1));
        t("m5", () -> MethodHandles.dropArgumentsToMatch(e(I, S), 0, Arrays.asList(S, null), 0));
        t("m6", () -> MethodHandles.dropArgumentsToMatch(e(I, S), 0, List.of(V, S), 1));
        t("m7", () -> MethodHandles.dropArgumentsToMatch(e(I, S), 1, List.of(S), 0));
        t("m8", () -> MethodHandles.dropArgumentsToMatch(e(I, S), 1, List.of(S), 1));
        t("d1", () -> MethodHandles.dropArguments(null, 0, S));
        t("d2", () -> MethodHandles.dropArguments(e(I), 0, (Class<?>[]) null));
        t("d3", () -> MethodHandles.dropArguments(e(I), 0, (List<Class<?>>) null));
        t("d4", () -> MethodHandles.dropReturn(null));
        t("e1", () -> MethodHandles.explicitCastArguments(null, mt(V)));
        t("e2", () -> MethodHandles.explicitCastArguments(e(V), null));
        t("z1", () -> MethodHandles.zero(null));
        t("z2", () -> MethodHandles.arrayConstructor(null));
        t("z3", () -> MethodHandles.arrayLength(null));
        t("z4", () -> MethodHandles.arrayElementGetter(null));
        t("z5", () -> MethodHandles.arrayElementSetter(null));
        t("v1", () -> MethodHandles.spreadInvoker(null, 1));
        t("v2", () -> MethodHandles.exactInvoker(null));
        t("v3", () -> MethodHandles.invoker(null));
        t("v4", () -> MethodHandles.spreadInvoker(mt(V, S), -1));
        t("v5", () -> MethodHandles.spreadInvoker(mt(V, S, I), 2));
        t("v6", () -> MethodHandles.spreadInvoker(mt(V, S, I), 0));
        t("v7", () -> MethodHandles.exactInvoker(mt(V, S)).invoke((MethodHandle) null, "a"));
        t("v8", () -> MethodHandles.invoker(mt(V, S)).invoke((MethodHandle) null, "a"));
        t("v9", () -> MethodHandles.spreadInvoker(mt(V, S, I), 2).invoke(e(V, S, I)));
        t("v10", () -> MethodHandles.spreadInvoker(mt(V, S, I), 2).invoke(e(V, S, I), (Object) null));
    }
}
