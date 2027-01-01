package com.example;

import java.util.*;

/** Values for classes, which the program computes when it asks first. */
public class Main {
    static void t(String n, java.util.concurrent.Callable<?> c) {
        try {
            System.out.println(n + " " + c.call());
        } catch (Throwable e) {
            System.out.println(n + " ! " + e);
        }
    }

    public static void main(String[] a) throws Exception {
        int[] n = {
            0
        };
        ClassValue<String> v = new ClassValue<>() {
            protected String computeValue(Class<?> c) {
                n[0]++;
                return c == int.class ? null : c.getSimpleName() + n[0];
            }
        };
        t("a", () -> v.get(String.class));
        t("b", () -> v.get(String.class));
        t("c", () -> v.get(int[].class));
        t("n", () -> v.get(int.class) + " " + v.get(int.class) + n[0]);
        t("np", () -> v.get(null));
        v.remove(String.class);
        v.remove(List.class);
        t("np", () -> {
            v.remove(null);
            return 1;
        });
        t("d", () -> v.get(String.class));
        t("e", () -> v.get(int[].class));
        int[] k = {
            0
        };
        ClassValue<Integer> w = new ClassValue<>() {
            protected Integer computeValue(Class<?> c) {
                k[0]++;
                if (k[0] < 4) remove(c);
                if (c == Map.class) return get(List.class) + 100;
                if (k[0] == 9) throw new IllegalStateException("nine");
                return k[0];
            }
        };
        t("rm", () -> w.get(List.class) + " " + k[0]);
        t("in", () -> w.get(Map.class) + " " + k[0]);
        k[0] = 8;
        t("ex", () -> w.get(Set.class));
        t("ex", () -> w.get(Set.class));
        int[] q = {
            0
        };
        ClassValue<Integer> x = new ClassValue<>() {
            protected Integer computeValue(Class<?> c) {
                if (q[0]++ < 2) return get(c) + 10;
                return q[0];
            }
        };
        t("self", () -> x.get(Set.class) + " " + q[0] + " " + x.get(Set.class));
    }
}
