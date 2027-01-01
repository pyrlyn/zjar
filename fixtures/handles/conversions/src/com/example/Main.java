package com.example;

import java.lang.invoke.*;
import java.util.*;

/** All pairs of types of asType and explicitCastArguments. */
public class Main {
    static MethodType mt(Class<?> r, Class<?>... p) {
        return MethodType.methodType(r, p);
    }

    static String show(Object o) {
        return o == null ? "null" : o instanceof Character c ? "'" + (int) c : o + ":" + o.getClass().getSimpleName();
    }

    static String err(Throwable e) {
        return "! " + e.getClass().getSimpleName() + ": " + e.getMessage();
    }

    public static void main(String[] a) throws Throwable {
        Values.main(a);
        Class<?>[] prims = {
            boolean.class, byte.class, short.class, char.class, int.class, long.class, float.class, double.class
        };
        Object[] vals = {
            true, (byte) -3, (short) 300, 'x', 70000, -5000000000L, 3.9f, -1e20, "s", null
        };
        Class<?>[] refs = {
            Object.class, Number.class, Comparable.class, java.io.Serializable.class, Integer.class, Boolean.class, Character.class, Long.class, String.class,
                    Runnable.class
        };
        for (Class<?> p : prims) {
            MethodHandle id = MethodHandles.identity(p);
            for (Class<?> r : refs) {
                MethodHandle h;
                try {
                    h = id.asType(mt(Object.class, r));
                } catch (Throwable e) {
                    System.out.println("as " + r.getSimpleName() + ">" + p + " " + err(e));
                    continue;
                }
                for (Object v : vals) if (v == null || r.isInstance(v)) {
                    String s;
                    try {
                        s = show(h.invoke(v));
                    } catch (Throwable e) {
                        s = err(e);
                    }
                    System.out.println("as " + r.getSimpleName() + ">" + p + " " + show(v) + " = " + s);
                }
            }
            for (Class<?> q : prims) {
                String s;
                try {
                    s = id.asType(mt(Object.class, q)).invoke(vals[List.of(prims).indexOf(q)]) + "";
                } catch (Throwable e) {
                    s = err(e);
                }
                System.out.println("pp " + q + ">" + p + " " + s);
            }
            for (Class<?> r : refs) {
                String s;
                try {
                    s = show(id.asType(mt(r, p)).invoke(vals[List.of(prims).indexOf(p)]));
                } catch (Throwable e) {
                    s = err(e);
                }
                System.out.println("pr " + p + ">" + r.getSimpleName() + " " + s);
            }
            for (Class<?> q : prims) {
                String s;
                try {
                    s = show(MethodHandles.explicitCastArguments(id, mt(Object.class, q)).invoke(vals[List.of(prims).indexOf(q)]));
                } catch (Throwable e) {
                    s = err(e);
                }
                System.out.println("xp " + q + ">" + p + " " + s);
                try {
                    s = show(MethodHandles.explicitCastArguments(id, mt(p, p)).invoke(vals[List.of(prims).indexOf(p)]));
                } catch (Throwable e) {
                    s = err(e);
                }
            }
            for (Class<?> r : refs) {
                MethodHandle h;
                try {
                    h = MethodHandles.explicitCastArguments(id, mt(Object.class, r));
                } catch (Throwable e) {
                    System.out.println("xr " + r.getSimpleName() + ">" + p + " " + err(e));
                    continue;
                }
                for (Object v : vals) if (v == null || r.isInstance(v)) {
                    String s;
                    try {
                        s = show(h.invoke(v));
                    } catch (Throwable e) {
                        s = err(e);
                    }
                    System.out.println("xr " + r.getSimpleName() + ">" + p + " " + show(v) + " = " + s);
                }
            }
            for (Class<?> r : refs) {
                String s;
                try {
                    s = show(MethodHandles.explicitCastArguments(id, mt(r, p)).invoke(vals[List.of(prims).indexOf(p)]));
                } catch (Throwable e) {
                    s = err(e);
                }
                System.out.println("xb " + p + ">" + r.getSimpleName() + " " + s);
            }
            for (Class<?> r : new Class<?>[] {void.class, String.class, int.class}) {
                String s;
                try {
                    s = show(MethodHandles.explicitCastArguments(MethodHandles.empty(mt(r)), mt(p)).invoke());
                } catch (Throwable e) {
                    s = err(e);
                }
                System.out.println("xv " + r + ">" + p + " " + s);
            }
            for (Object v : vals) {
                String s;
                try {
                    s = show(MethodHandles.constant(p, v).invoke());
                } catch (Throwable e) {
                    s = err(e);
                }
                System.out.println("co " + p + " " + show(v) + " = " + s);
            }
        }
        MethodHandle os = MethodHandles.identity(Object.class);
        for (Class<?> r : refs) for (Object v : vals) {
            String s;
            try {
                s = show(os.asType(mt(r, Object.class)).invoke(v));
            } catch (Throwable e) {
                s = err(e);
            }
            System.out.println("rr " + r.getSimpleName() + " " + show(v) + " = " + s);
            try {
                s = show(MethodHandles.identity(r).asType(mt(Object.class, Object.class)).invoke(v));
            } catch (Throwable e) {
                s = err(e);
            }
            System.out.println("ra " + r.getSimpleName() + " " + show(v) + " = " + s);
            try {
                s = show(MethodHandles.explicitCastArguments(MethodHandles.identity(r), mt(Object.class, Object.class)).invoke(v));
            } catch (Throwable e) {
                s = err(e);
            }
            System.out.println("rx " + r.getSimpleName() + " " + show(v) + " = " + s);
            try {
                s = show(MethodHandles.constant(r, v).invoke());
            } catch (Throwable e) {
                s = err(e);
            }
            System.out.println("rc " + r.getSimpleName() + " " + show(v) + " = " + s);
        }
    }
}
