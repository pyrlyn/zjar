package com.example;

import java.lang.invoke.*;
import java.util.*;

/** Loops, with every wrong kind of part. */
public class Main {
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

    public static void main(String[] args) throws Throwable {
        Counted.main(args);
        Class<?> I = int.class, V = void.class, S = String.class, B = boolean.class, L = long.class;
        MethodHandle[] inits = {
            null, e(V)
        }, steps = {
            null, e(V), e(V, I)
        }, finis = {
            null, e(S), e(S, I)
        };
        MethodHandle[] preds = {
            e(B), e(B, I)
        };
        for (int i = 0; i < 2; i++) for (int s = 0; s < 3; s++) for (int p = 0; p < 2; p++) for (int f = 0; f < 3; f++) {
            MethodHandle[] v = {
                inits[i], steps[s], preds[p], finis[f]
            };
            t("" + i + s + p + f + " after", () -> MethodHandles.loop(c(e(I), e(I, I)), v).type());
            t("" + i + s + p + f + " before", () -> MethodHandles.loop(v, c(e(I), e(I, I))).type());
            t("" + i + s + p + f + " alone", () -> MethodHandles.loop(c(e(I), e(I, I), e(B), e(S, I)), c(inits[1], steps[2])).type());
            t("" + i + s + p + f + " two", () -> MethodHandles.loop(c(e(I), e(I, I)), v, v).type());
            t("" + i + s + p + f + " mid", () -> MethodHandles.loop(c(e(I), e(I, I)), v, c(e(L), e(L, I, L))).type());
        }
        t("ne2", () -> MethodHandles.loop(c(e(I), e(I, I)), c(e(V), e(V, I)), c(null, null, e(B, I), e(S, I))).type());
        t("ne3", () -> MethodHandles.loop(c(e(I), e(I, I)), c(e(V), e(V)), c(null, null, e(B), e(S))).type());
        t("ne4", () -> MethodHandles.loop(c(e(I), e(I, I)), c(null, null, e(B), e(S)), c(null, null, e(B), e(S))).type());
        t("ne5", () -> MethodHandles.loop(c(null, null, e(B), e(S)), c(null, null, e(B), e(S))).type());
        t("ne6", () -> MethodHandles.loop(c(null, e(V), e(B), e(S)), c(null, e(V), e(B), e(S))).type());
        t("ne7", () -> MethodHandles.loop(c(null, null, e(B), e(S)), c(e(I), e(I, I))).type());
    }
}
