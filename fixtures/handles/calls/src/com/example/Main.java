package com.example;

import java.lang.invoke.*;
import java.util.*;
import java.util.function.*;

/** Handles of methods, constructors and fields, and what calls of them convert. */
public class Main {
    interface Act {
        Object run() throws Throwable;
    }

    static void t(String n, Act c) {
        try {
            Object o = c.run();
            System.out.println(n + " " + show(o));
        } catch (Throwable e) {
            System.out.println(n + " ! " + e + (e.getCause() != null ? " / " + e.getCause() : ""));
        }
    }

    static String show(Object o) {
        return o instanceof Object[] a ? Arrays.deepToString(a) : o instanceof int[] b ? Arrays.toString(b) : o == null ? "null" : o instanceof MethodHandle ? o.toString() : o.toString().replaceAll("@[0-9a-f]+", "@") + ":" + o.getClass().getSimpleName();
    }

    static int add(int a, int b) {
        return a + b;
    }

    static long wide(long a, double b) {
        return a + (long) b;
    }

    static String join(String a, Object b) {
        return a + b;
    }

    static void nothing() {
    }

    static String all(Object... x) {
        return Arrays.deepToString(x);
    }

    static String some(String f, int... x) {
        return f + Arrays.toString(x);
    }

    static void boom(String s) {
        throw new IllegalStateException(s);
    }

    static byte by(byte b) {
        return b;
    }

    static char ch(char c) {
        return c;
    }

    static boolean bo(boolean b) {
        return !b;
    }

    static short sh(short s) {
        return s;
    }

    static float fl(float f) {
        return f;
    }

    static Integer boxed(Integer i) {
        return i;
    }

    static List<String> list(List<String> l) {
        return l;
    }
    int f = 5;
    final int g = 6;
    static int s = 7;
    static final String C = "const";
    private String p = "priv";
    volatile long w = 9;
    Main self() {
        return this;
    }
    int plus(int x) {
        return f + x;
    }
    private int hidden(int x) {
        return -x;
    }
    Main() {
    }
    Main(int f) {
        this.f = f;
    }

    @Override public String toString() {
        return "Main" + f;
    }

    static class Sub extends Main {
        @Override int plus(int x) {
            return 100 + x;
        }

        @Override public String toString() {
            return "Sub";
        }
        MethodHandle up() throws Throwable {
            return MethodHandles.lookup().findSpecial(Main.class, "plus", MethodType.methodType(int.class, int.class), Sub.class);
        }
    }

    interface Greet {
        default String hi(String n) {
            return "hi " + n;
        }
        String name();

        static String st() {
            return "static";
        }
    }

    static MethodType mt(Class<?> r, Class<?>... p) {
        return MethodType.methodType(r, p);
    }

    public static void main(String[] a) throws Throwable {
        Few.main(a);
        Simple.main(a);
        MethodHandles.Lookup l = MethodHandles.lookup();
        MethodHandle add = l.findStatic(Main.class, "add", mt(int.class, int.class, int.class)), wide = l.findStatic(Main.class, "wide", mt(long.class, long.class,
                double.class)), join = l.findStatic(Main.class, "join", mt(String.class, String.class, Object.class)), nothing = l.findStatic(Main.class,
                        "nothing", mt(void.class)), all = l.findStatic(Main.class, "all", mt(String.class, Object[].class)), some = l.findStatic(Main.class,
                                "some", mt(String.class, String.class, int[].class)), boom = l.findStatic(Main.class, "boom", mt(void.class, String.class)),
                                        plus = l.findVirtual(Main.class, "plus", mt(int.class, int.class));
        t("show", () -> add + " " + wide + " " + join + " " + nothing + " " + all + " " + plus + " " + add.type());
        t("exact", () -> (int) add.invokeExact(1, 2));
        t("exact", () -> {
            Object o = add.invokeExact(1, 2);
            return o;
        });
        t("exact", () -> {
            add.invokeExact(1, 2);
            return 0;
        });
        t("exact", () -> (int) add.invokeExact((short) 1, 2));
        t("exact", () -> (long) add.invokeExact(1, 2));
        t("exact", () -> (String) join.invokeExact("a", "b"));
        t("exact", () -> (String) join.invokeExact("a", (Object) "b"));
        t("exact", () -> {
            nothing.invokeExact();
            return "ok";
        });
        t("exact", () -> (Object) nothing.invokeExact());
        t("inv", () -> (int) add.invoke(1, 2));
        t("inv", () -> add.invoke(1, 2));
        t("inv", () -> {
            add.invoke(1, 2);
            return 1;
        });
        t("inv", () -> (long) add.invoke((short) 1, 'a'));
        t("inv", () -> (double) add.invoke((byte) 1, 2));
        t("inv", () -> (short) add.invoke(1, 2));
        t("inv", () -> add.invoke(1L, 2));
        t("inv", () -> add.invoke((Object) 1, (Object) 2));
        t("inv", () -> add.invoke((Object) 1L, 2));
        t("inv", () -> add.invoke((Object) null, 2));
        t("inv", () -> add.invoke((Integer) null, 2));
        t("inv", () -> add.invoke((Object) (short) 1, (Object) 'b'));
        t("inv", () -> add.invoke("1", 2));
        t("inv", () -> (Integer) add.invoke(1, 2));
        t("inv", () -> (Long) add.invoke(1, 2));
        t("inv", () -> (Number) add.invoke(1, 2));
        t("inv", () -> (Comparable<?>) add.invoke(1, 2));
        t("inv", () -> (String) add.invoke(1, 2));
        t("inv", () -> add.invoke(1));
        t("inv", () -> add.invoke());
        t("inv", () -> add.invoke(1, 2, 3));
        t("inv", () -> nothing.invoke());
        t("inv", () -> (int) nothing.invoke());
        t("inv", () -> (String) nothing.invoke());
        t("inv", () -> wide.invoke(1, 2));
        t("inv", () -> wide.invoke(1, 2f));
        t("inv", () -> join.invoke((Object) "a", 1));
        t("inv", () -> join.invoke((Object) 1, 1));
        t("inv", () -> join.invoke(null, null));
        t("inv", () -> (Integer) join.invoke("x", "y"));
        t("inv", () -> (CharSequence) join.invoke("x", 'c'));
        t("inv", () -> (int) join.invoke("x", 'c'));
        t("inv", () -> (Runnable) (Object) join.invoke("x", 'c'));
        t("inv", () -> (Runnable) join.invoke("x", 'c'));
        t("boom", () -> {
            boom.invokeExact("x");
            return 1;
        });
        t("boom", () -> boom.invoke((Object) "y"));
        t("boom", () -> boom.invokeWithArguments("z"));
        t("args", () -> add.invokeWithArguments(1, 2));
        t("args", () -> add.invokeWithArguments(List.of(1, 2)));
        t("args", () -> add.invokeWithArguments(1));
        t("args", () -> add.invokeWithArguments(1, 2, 3));
        t("args", () -> add.invokeWithArguments("a", 2));
        t("args", () -> add.invokeWithArguments(null, 2));
        t("args", () -> add.invokeWithArguments((Object[]) null));
        t("args", () -> add.invokeWithArguments((List<?>) null));
        t("args", () -> nothing.invokeWithArguments());
        t("args", () -> add.invokeWithArguments((byte) 1, 'c'));
        t("args", () -> all.invokeWithArguments(1, "b", null));
        t("args", () -> all.invokeWithArguments());
        t("args", () -> all.invokeWithArguments((Object) new Object[] {1, 2}));
        t("args", () -> some.invokeWithArguments("f", 1, 2));
        t("args", () -> some.invokeWithArguments("f", "g"));
        t("args", () -> some.invokeWithArguments("f", new int[] {3}));
        t("var", () -> all.isVarargsCollector() + " " + add.isVarargsCollector() + " " + some.isVarargsCollector());
        t("var", () -> all.invoke(1, 2, "c"));
        t("var", () -> all.invoke());
        t("var", () -> all.invoke((Object) new Object[] {1}));
        t("var", () -> all.invoke(new Object[] {1}));
        t("var", () -> all.invoke(new String[] {"q"}));
        t("var", () -> all.invoke((Object) null));
        t("var", () -> all.invoke((Object[]) null));
        t("var", () -> (String) all.invokeExact(1));
        t("var", () -> (String) all.invokeExact(new Object[] {1}));
        t("var", () -> some.invoke("s"));
        t("var", () -> some.invoke("s", 1, (short) 2));
        t("var", () -> some.invoke("s", 1L));
        t("var", () -> some.invoke("s", new int[] {4}));
        t("var", () -> some.invoke("s", (Object) 4));
        t("var", () -> all.asFixedArity() + " " + all.asFixedArity().isVarargsCollector() + " " + (all.asFixedArity() == all) + (add.asFixedArity() == add));
        t("var", () -> all.asFixedArity().invoke(1, 2));
        t("var", () -> all.withVarargs(true) == all);
        t("var", () -> all.withVarargs(false).isVarargsCollector());
        t("var", () -> add.withVarargs(true));
        t("var", () -> add.withVarargs(false) == add);
        t("var", () -> nothing.withVarargs(true));
        t("var", () -> all.asFixedArity().asVarargsCollector(String[].class).invoke("a", "b"));
        t("var", () -> all.asFixedArity().asVarargsCollector(int[].class));
        t("var", () -> all.asVarargsCollector(Object.class));
        t("var", () -> all.asVarargsCollector(Object[].class) == all);
        t("var", () -> join.asVarargsCollector(String[].class).invoke("a", "b", "c"));
        t("var", () -> join.asVarargsCollector(Object[].class).type());
        t("type", () -> add.asType(mt(long.class, byte.class, Integer.class)));
        t("type", () -> add.asType(add.type()) == add);
        t("type", () -> add.asType(mt(String.class, int.class, int.class)));
        t("type", () -> add.asType(mt(int.class, long.class, int.class)));
        t("type", () -> add.asType(mt(int.class, int.class)));
        t("type", () -> add.asType(mt(byte.class, int.class, int.class)));
        t("type", () -> add.asType(mt(Long.class, int.class, int.class)));
        t("type", () -> add.asType(mt(Object.class, Long.class, int.class)));
        t("type", () -> add.asType(mt(Object.class, Number.class, Comparable.class)).invoke((Number) 1, (Comparable) 2));
        t("type", () -> add.asType(mt(void.class, int.class, int.class)).invoke(1, 2));
        t("type", () -> nothing.asType(mt(int.class)).invoke());
        t("type", () -> nothing.asType(mt(Object.class)).invoke());
        t("type", () -> nothing.asType(mt(boolean.class)).invoke());
        t("type", () -> add.asType(null));
        t("type", () -> join.asType(mt(Object.class, Object.class, int.class)).invoke((Object) "s", 3));
        t("type", () -> add.asType(mt(float.class, char.class, short.class)).invoke('a', (short) 1));
        t("type", () -> add.asType(mt(boolean.class, int.class, int.class)));
        t("type", () -> add.asType(mt(Object.class, Object.class, String.class)));
        t("type", () -> add.asType(mt(Serializable2.class, int.class, int.class)));
        t("bind", () -> plus.bindTo(new Main(3)).invoke(4));
        t("bind", () -> plus.bindTo(new Sub()).invoke(4));
        t("bind", () -> plus.bindTo("x"));
        t("bind", () -> plus.bindTo(null));
        t("bind", () -> plus.bindTo(null).invoke(1));
        t("bind", () -> add.bindTo(1));
        t("bind", () -> nothing.bindTo(1));
        t("bind", () -> join.bindTo("J").bindTo(2).invoke());
        t("bind", () -> join.bindTo("J") + " " + join.bindTo("J").type());
        t("bind", () -> join.bindTo(2));
        t("bind", () -> all.bindTo(new Object[] {1}).invoke());
        t("bind", () -> some.bindTo("x").isVarargsCollector());
        t("bind", () -> some.bindTo("x").invoke(1, 2));
        t("virt", () -> plus.invoke(new Main(), 1));
        t("virt", () -> plus.invoke((Main) null, 1));
        t("virt", () -> plus.invoke((Object) new Main(), 1));
        t("virt", () -> plus.invoke((Object) "s", 1));
        t("virt", () -> plus.invoke(new Sub(), 1));
        t("virt", () -> (int) plus.invokeExact(new Sub(), 1));
        t("virt", () -> (int) plus.invokeExact((Main) new Sub(), 1));
        t("spec", () -> new Sub().up().invoke(new Sub(), 1));
        t("spec", () -> new Sub().up());
        for (MethodType x : new MethodType[] {mt(int.class, String.class, String.class, int.class)}) {
            MethodHandle sp = join.asSpreader(Object[].class, 2);
            t("spread", () -> sp.type());
            t("spread", () -> sp.invoke(new Object[] {"a", 1}));
            t("spread", () -> sp.invoke(new Object[] {"a"}));
            t("spread", () -> sp.invoke((Object[]) null));
            t("spread", () -> sp.invoke(new Object[] {1, 1}));
        }
        t("spread", () -> add.asSpreader(int[].class, 2).invoke(new int[] {1, 2}));
        t("spread", () -> add.asSpreader(int[].class, 1).invoke(1, new int[] {2}));
        t("spread", () -> add.asSpreader(int[].class, 1).invoke(1, new int[] {2, 3}));
        t("spread", () -> add.asSpreader(Object[].class, 0).invoke(1, 2, null));
        t("spread", () -> add.asSpreader(Object[].class, 0).invoke(1, 2, new Object[0]));
        t("spread", () -> add.asSpreader(Object[].class, 0).invoke(1, 2, new Object[1]));
        t("spread", () -> add.asSpreader(Object[].class, 3));
        t("spread", () -> add.asSpreader(Object[].class, -1));
        t("spread", () -> add.asSpreader(Object.class, 1));
        t("spread", () -> add.asSpreader(String[].class, 1));
        t("spread", () -> add.asSpreader(long[].class, 1));
        t("spread", () -> add.asSpreader(0, int[].class, 1).invoke(new int[] {1}, 2));
        t("spread", () -> add.asSpreader(1, int[].class, 2));
        t("spread", () -> add.asSpreader(-1, int[].class, 1));
        t("spread", () -> add.asSpreader(3, int[].class, 0));
        t("spread", () -> add.asSpreader(null, 1));
        t("spread", () -> add.asSpreader(Integer[].class, 2).invoke(new Integer[] {1, null}));
        t("spread", () -> add.asSpreader(short[].class, 2).invoke(new short[] {1, 5}));
        t("coll", () -> all.asCollector(Object[].class, 2).type());
        t("coll", () -> all.asCollector(Object[].class, 2).invoke(1, 2));
        t("coll", () -> all.asCollector(Object[].class, 0).invoke());
        t("coll", () -> all.asCollector(String[].class, 1).invoke("a"));
        t("coll", () -> all.asCollector(Object[].class, -1));
        t("coll", () -> all.asCollector(Object[].class, 256));
        t("coll", () -> all.asCollector(Object[].class, 255));
        t("coll", () -> all.asCollector(int[].class, 1));
        t("coll", () -> join.asCollector(int[].class, 2).invoke("a", 1, 2));
        t("coll", () -> join.asCollector(Integer.class, 2));
        t("coll", () -> join.asCollector(0, String[].class, 1));
        t("coll", () -> join.asCollector(1, Object[].class, 1).invoke("a", 2));
        t("coll", () -> join.asCollector(2, Object[].class, 1));
        t("coll", () -> nothing.asCollector(Object[].class, 1));
        t("coll", () -> all.asCollector(Object[].class, 1).isVarargsCollector());
        t("coll", () -> all.asCollector(null, 1));
        MethodHandle z = null;
        t("npe", () -> (int) z.invokeExact(1));
        t("npe", () -> z.invoke("a", 1, 2L, new int[0], new String[0][]));
        t("npe", () -> {
            z.invoke();
            return 1;
        });
        t("prim", () -> l.findStatic(Main.class, "by", mt(byte.class, byte.class)).invoke((byte) 3));
        t("prim", () -> l.findStatic(Main.class, "by", mt(byte.class, byte.class)).invoke((Object) 3));
        t("prim", () -> l.findStatic(Main.class, "by", mt(byte.class, byte.class)).invoke(3));
        t("prim", () -> l.findStatic(Main.class, "bo", mt(boolean.class, boolean.class)).invoke((Object) true));
        t("prim", () -> l.findStatic(Main.class, "bo", mt(boolean.class, boolean.class)).invoke(1));
        t("prim", () -> l.findStatic(Main.class, "ch", mt(char.class, char.class)).invoke((Object) 'x'));
        t("prim", () -> l.findStatic(Main.class, "fl", mt(float.class, float.class)).invoke((Object) 2L));
        t("prim", () -> l.findStatic(Main.class, "fl", mt(float.class, float.class)).invoke(2L));
        t("prim", () -> l.findStatic(Main.class, "sh", mt(short.class, short.class)).invoke((Object) (byte) 2));
        t("prim", () -> l.findStatic(Main.class, "boxed", mt(Integer.class, Integer.class)).invoke(2));
        t("prim", () -> l.findStatic(Main.class, "boxed", mt(Integer.class, Integer.class)).invoke((byte) 2));
        t("prim", () -> (long) l.findStatic(Main.class, "boxed", mt(Integer.class, Integer.class)).invoke(2));
        t("prim", () -> (int) l.findStatic(Main.class, "boxed", mt(Integer.class, Integer.class)).invoke((Integer) null));
        t("prim", () -> (int) l.findStatic(Main.class, "join", mt(String.class, String.class, Object.class)).asType(mt(Object.class, String.class,
                Object.class)).invoke("a", 1));
    }

    interface Serializable2 {
    }
}
