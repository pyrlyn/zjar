package com.example;

import java.lang.invoke.*;
import java.util.*;

/** Joins of texts by StringConcatFactory. */
public class Main {
    interface A {
        Object r() throws Throwable;
    }
    static int k;

    static void t(A a) {
        k++;
        try {
            Object o = a.r();
            System.out.println(k + " " + (o instanceof String s ? "'" + s + "'" : o));
        } catch (Throwable x) {
            System.out.print(k + " ! " + x);
            for (Throwable c = x.getCause(); c != null; c = c.getCause()) System.out.print(" / " + c);
            System.out.println();
        }
    }

    static class P {
        String s;
        P(String s) {
            this.s = s;
        }
        public String toString() {
            return s;
        }
    }

    static class Thrower {
        public String toString() {
            throw new IllegalStateException("ts");
        }
    }

    static MethodType m(Class<?> r, Class<?>... p) {
        return MethodType.methodType(r, p);
    }

    public static void main(String[] args) throws Throwable {
        MethodHandles.Lookup l = MethodHandles.lookup(), p = MethodHandles.publicLookup();
        Class<String> S = String.class;
        Class<?>[] types = {
            int.class, long.class, byte.class, short.class, char.class, boolean.class, float.class, double.class, String.class, Object.class, Integer.class,
                    char[].class, P.class, CharSequence.class
        };
        Object[] values = {
            -5, 1L << 40, (byte) -3, (short) 300, 'é', true, 1.5f, 1e100, "st€", List.of(1, "a"), 7, null, new P("pp"), new StringBuilder("sb")
        };
        for (int i = 0; i < types.length; i++) {
            int n = i;
            t(() -> StringConcatFactory.makeConcat(l, "x", m(S, types[n])).getTarget().invokeWithArguments(values[n]));
            t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", m(S, types[n]), "a\1b").dynamicInvoker().invokeWithArguments(values[n]));
        }
        t(() -> StringConcatFactory.makeConcat(l, "x", m(S, types)).getTarget().invokeWithArguments(values));
        t(() -> StringConcatFactory.makeConcat(l, "x", m(S)).getTarget().invoke());
        t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", m(S), "only").getTarget().invoke());
        t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", m(S), "").getTarget().invoke());
        t(() -> StringConcatFactory.makeConcat(l, "x", m(S, P.class, P.class)).getTarget().invoke(new P(null), (P) null));
        t(() -> StringConcatFactory.makeConcat(l, "x", m(S, Thrower.class)).getTarget().invoke(new Thrower()));
        t(() -> StringConcatFactory.makeConcat(l, "x", m(S, String.class)).getTarget().invoke((String) null));
        t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", m(S, int.class, String.class), "\1-\2-\1\2", "c1", 9).getTarget().invoke(1, "z"));
        t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", m(S), "\2\2\2", String.class, 1.5, 'c').getTarget().invoke());
        t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", m(S), "\2", "\1\2").getTarget().invoke());
        t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", m(S, int.class), "ab"));
        t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", m(S), "a\1"));
        t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", m(S), "a\2"));
        t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", m(S), "a", "b"));
        t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", m(S), "a\2", (Object) null));
        t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", m(S, int.class), "\1\1"));
        t(() -> StringConcatFactory.makeConcat(l, "x", m(int.class, int.class)));
        t(() -> StringConcatFactory.makeConcat(l, "x", m(void.class)));
        t(() -> StringConcatFactory.makeConcat(l, "x", m(Object.class, int.class)).getTarget().type());
        t(() -> StringConcatFactory.makeConcat(l, "x", m(Object.class, int.class)).getTarget().invoke(3));
        t(() -> StringConcatFactory.makeConcat(l, "x", m(CharSequence.class, int.class)).getTarget().type());
        t(() -> StringConcatFactory.makeConcat(l, "x", m(Comparable.class)).type());
        t(() -> StringConcatFactory.makeConcat(l, "x", m(Integer.class)).type());
        t(() -> StringConcatFactory.makeConcat(p, "x", m(S, int.class)));
        t(() -> StringConcatFactory.makeConcat(l.in(String.class), "x", m(S, int.class)));
        t(() -> StringConcatFactory.makeConcat(null, "x", m(S)));
        t(() -> StringConcatFactory.makeConcat(l, null, m(S)));
        t(() -> StringConcatFactory.makeConcat(l, "x", null));
        t(() -> StringConcatFactory.makeConcat(l, "", m(S)).type());
        t(() -> StringConcatFactory.makeConcatWithConstants(null, "x", m(S), ""));
        t(() -> StringConcatFactory.makeConcatWithConstants(l, null, m(S), ""));
        t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", null, ""));
        t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", m(S), null));
        t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", m(S), "", (Object[]) null));
        t(() -> StringConcatFactory.makeConcatWithConstants(p, "x", m(int.class), "\2"));
        for (int n : new int[] {199, 200, 201, 254}) t(() -> {
            Class<?>[] many = new Class<?>[n];
            Arrays.fill(many, int.class);
            Object[] v = new Object[n];
            Arrays.fill(v, 1);
            return ((String) StringConcatFactory.makeConcat(l, "x", m(S, many)).getTarget().invokeWithArguments(v)).length();
        });
        t(() -> {
            Class<?>[] many = new Class<?>[101];
            Arrays.fill(many, long.class);
            Object[] v = new Object[101];
            Arrays.fill(v, 1L);
            return ((String) StringConcatFactory.makeConcat(l, "x", m(S, many)).getTarget().invokeWithArguments(v)).length();
        });
        CallSite c = StringConcatFactory.makeConcat(l, "x", m(S, int.class, double.class));
        t(() -> c.getClass());
        t(() -> c.getTarget());
        t(() -> c.type());
        t(() -> (String) c.getTarget().invokeExact(1, 2.0));
        t(() -> c.getTarget().invoke("1", 2.0));
        t(() -> {
            c.setTarget(c.getTarget());
            return 1;
        });
        t(() -> {
            String a = "é";
            return (String) StringConcatFactory.makeConcat(l, "x", m(S, S)).getTarget().invokeExact(a) == a;
        });
        for (String r : new String[] {"", "\2", "\2\2", "\2\2\2", "\1", "\1\2", "\2\1", "\1\1\2\2", "\2x\2"}) for (Object[] o : new Object[][] {{}, {"a"}, {"a",
                "b"}, {"a", null}, {null, "b"}, {"a", "b", "c"}}) for (MethodType y : new MethodType[] {m(S), m(S,
                        int.class)}) t(() -> StringConcatFactory.makeConcatWithConstants(l, "x", y, r, o).type());
        t(() -> new StringConcatException("m"));
        t(() -> new StringConcatException("m", new Error("e")).getCause());
        t(() -> new StringConcatException(null));
        t(() -> new LambdaConversionException());
        t(() -> new LambdaConversionException("m"));
        t(() -> new LambdaConversionException("m", new Error("c")));
        t(() -> new LambdaConversionException(new Error("c")));
        t(() -> {
            var e = new LambdaConversionException("m", null, false, false);
            e.addSuppressed(new Error());
            return e.getSuppressed().length + " " + e.getStackTrace().length;
        });
    }
}
