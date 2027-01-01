package com.example;

import java.lang.invoke.*;
import java.util.*;
import java.util.function.*;

/** Calls the factory of function objects itself. */
public class Main {
    interface A {
        Object r() throws Throwable;
    }

    static void t(String n, A a) {
        try {
            Object o = a.r();
            System.out.println(n + " " + o);
        } catch (Throwable x) {
            System.out.print(n + " ! " + x.toString().replaceAll("Receiver class \\S+", "Receiver class C"));
            for (Throwable c = x.getCause(); c != null; c = c.getCause()) System.out.print(" / " + c);
            System.out.println();
        }
    }

    static MethodType m(Class<?> r, Class<?>... p) {
        return MethodType.methodType(r, p);
    }

    static int twice(int x) {
        return 2 * x;
    }

    static Integer boxed(Integer x) {
        return x + 1;
    }

    static String join(String a, int b, Object c) {
        return a + b + c;
    }

    static void nothing() {
        System.out.println("ran");
    }

    static void boom() throws java.io.IOException {
        throw new java.io.IOException("b");
    }

    static boolean is(Object o) {
        return o != null;
    }
    private int field = 4;
    private int inst(int a) {
        return a + field;
    }
    public String toString() {
        return "Main";
    }
    Main() {
    }
    Main(String s) {
        field = s.length();
    }

    static long wide(int x) {
        return x;
    }

    static Number num(Number x) {
        return x;
    }

    static Object any(Object x) {
        return x;
    }

    static Long lng(Object x) {
        return 7L;
    }

    static char chr(short x) {
        return (char) x;
    }

    static Object many(Object... a) {
        return a.length;
    }

    interface Def {
        int f(int a);
        default int g(int a) {
            return f(a) + 100;
        }
    }

    interface Two {
        int a();
        int b();
    }

    interface None {
    }

    static abstract class Abs {
        abstract int f();
    }

    interface Gen<T> {
        T f(T t);
    }

    interface Sub extends Gen<Integer> {
    }

    interface Mark {
    }

    interface G2 {
        void x(String n, MethodType f, Object... r);
    }

    interface Ob {
        boolean equals(Object o);
        int z();
    }

    interface Wide {
        long f(int a);
    }

    interface V {
        void f(int a);
    }

    public static void main(String[] args) throws Throwable {
        MethodHandles.Lookup l = MethodHandles.lookup(), p = MethodHandles.publicLookup();
        Class<Main> T = Main.class;
        Class<?> I = int.class, O = Object.class;
        MethodHandle twice = l.findStatic(T, "twice", m(I, I)), boxed = l.findStatic(T, "boxed", m(Integer.class, Integer.class)), join = l.findStatic(T, "join",
                m(String.class, String.class, I, O)), nothing = l.findStatic(T, "nothing", m(void.class)), inst = l.findVirtual(T, "inst", m(I, I)),
                        make = l.findConstructor(T, m(void.class, String.class)), len = l.findVirtual(String.class, "length", m(I));
        IntUnaryOperator a = (IntUnaryOperator) LambdaMetafactory.metafactory(l, "applyAsInt", m(IntUnaryOperator.class), m(I, I), twice, m(I,
                I)).getTarget().invokeExact();
        t("iu", () -> a.applyAsInt(4));
        t("iu", () -> a.andThen(a).applyAsInt(4));
        t("iu", () -> a.equals(a) + " " + a.equals(null) + " " + (a.hashCode() == a.hashCode()) + " " + Arrays.toString(a.getClass().getInterfaces()));
        CallSite c = LambdaMetafactory.metafactory(l, "applyAsInt", m(IntUnaryOperator.class), m(I, I), twice, m(I, I));
        t("same", () -> c.getTarget().invoke() == c.getTarget().invoke());
        t("site", () -> c.getClass() + " " + c.type());
        t("fun", () -> ((Function) LambdaMetafactory.metafactory(l, "apply", m(Function.class), m(O, O), boxed, m(Integer.class,
                Integer.class)).getTarget().invoke()).apply(6));
        t("fun", () -> ((Function) LambdaMetafactory.metafactory(l, "apply", m(Function.class), m(O, O), boxed, m(Integer.class,
                Integer.class)).getTarget().invoke()).apply("x"));
        t("funp", () -> ((Function) LambdaMetafactory.metafactory(l, "apply", m(Function.class), m(O, O), twice, m(Integer.class,
                Integer.class)).getTarget().invoke()).apply(6));
        t("funp", () -> ((Function) LambdaMetafactory.metafactory(l, "apply", m(Function.class), m(O, O), twice, m(Integer.class,
                Integer.class)).getTarget().invoke()).apply(null));
        CallSite d = LambdaMetafactory.metafactory(l, "apply", m(Function.class, String.class, I), m(O, O), join, m(String.class, O));
        t("cap", () -> ((Function) d.getTarget().invoke("a", 3)).apply(List.of()));
        t("cap", () -> d.getTarget().invoke("a", 3) == d.getTarget().invoke("a", 3));
        t("cap", () -> d.type());
        t("run", () -> {
            ((Runnable) LambdaMetafactory.metafactory(l, "run", m(Runnable.class), m(void.class), nothing, m(void.class)).getTarget().invokeExact()).run();
            return 1;
        });
        t("boom", () -> {
            ((Runnable) LambdaMetafactory.metafactory(l, "run", m(Runnable.class), m(void.class), l.findStatic(T, "boom", m(void.class)),
                    m(void.class)).getTarget().invokeExact()).run();
            return 1;
        });
        t("inst", () -> ((IntUnaryOperator) LambdaMetafactory.metafactory(l, "applyAsInt", m(IntUnaryOperator.class, T), m(I, I), inst, m(I,
                I)).getTarget().invoke(new Main())).applyAsInt(3));
        t("inst", () -> ((IntUnaryOperator) LambdaMetafactory.metafactory(l, "applyAsInt", m(IntUnaryOperator.class, T), m(I, I), inst, m(I,
                I)).getTarget().invoke((Main) null)).applyAsInt(3));
        t("make", () -> ((Function) LambdaMetafactory.metafactory(l, "apply", m(Function.class), m(O, O), make, m(T, String.class)).getTarget().invoke()).apply("abc"));
        t("len", () -> ((ToIntFunction) LambdaMetafactory.metafactory(l, "applyAsInt", m(ToIntFunction.class), m(I, O), len, m(I,
                String.class)).getTarget().invoke()).applyAsInt("abc"));
        t("def", () -> ((Def) LambdaMetafactory.metafactory(l, "f", m(Def.class), m(I, I), twice, m(I, I)).getTarget().invoke()).g(3));
        t("gen", () -> ((Sub) LambdaMetafactory.metafactory(l, "f", m(Sub.class), m(O, O), boxed, m(Integer.class, Integer.class)).getTarget().invoke()).f(3));
        t("wide", () -> ((Wide) LambdaMetafactory.metafactory(l, "f", m(Wide.class), m(long.class, I), twice, m(long.class, I)).getTarget().invoke()).f(3));
        t("void", () -> {
            ((V) LambdaMetafactory.metafactory(l, "f", m(V.class), m(void.class, I), twice, m(void.class, I)).getTarget().invoke()).f(3);
            return 2;
        });
        t("supp", () -> ((Supplier) LambdaMetafactory.metafactory(l, "get", m(Supplier.class, I), m(O), twice, m(Integer.class)).getTarget().invoke(4)).get());
        t("two", () -> ((Two) LambdaMetafactory.metafactory(l, "a", m(Two.class, I), m(I), twice, m(I)).getTarget().invoke(3)).a());
        t("two", () -> ((Two) LambdaMetafactory.metafactory(l, "a", m(Two.class, I), m(I), twice, m(I)).getTarget().invoke(3)).b());
        t("none", () -> LambdaMetafactory.metafactory(l, "x", m(None.class), m(I, I), twice, m(I, I)).getTarget().invoke() instanceof None);
        t("other", () -> ((Def) LambdaMetafactory.metafactory(l, "zz", m(Def.class), m(I, I), twice, m(I, I)).getTarget().invoke()).f(1));
        t("g", () -> ((Def) LambdaMetafactory.metafactory(l, "g", m(Def.class), m(I, I), twice, m(I, I)).getTarget().invoke()).g(1));
        t("ob", () -> ((Ob) LambdaMetafactory.metafactory(l, "z", m(Ob.class, I), m(I), twice, m(I)).getTarget().invoke(9)).z());
        class E {
            void x(String n, MethodHandles.Lookup k, String name, MethodType f, MethodType i, MethodHandle h, MethodType y) {
                t(n, () -> LambdaMetafactory.metafactory(k, name, f, i, h, y).type());
            }
        }
        E e = new E();
        MethodType F = m(Function.class), OO = m(O, O), II = m(I, I), U = m(IntUnaryOperator.class);
        e.x("nul", null, "apply", F, OO, boxed, OO);
        e.x("nul", l, null, F, OO, boxed, OO);
        e.x("nul", l, "apply", null, OO, boxed, OO);
        e.x("nul", l, "apply", F, null, boxed, OO);
        e.x("nul", l, "apply", F, OO, null, OO);
        e.x("nul", l, "apply", F, OO, boxed, null);
        e.x("look", p, "applyAsInt", U, II, twice, II);
        e.x("look", l.in(String.class), "applyAsInt", U, II, twice, II);
        e.x("look", l.dropLookupMode(MethodHandles.Lookup.PRIVATE), "applyAsInt", U, II, twice, II);
        e.x("look", l.dropLookupMode(MethodHandles.Lookup.ORIGINAL), "applyAsInt", U, II, twice, II);
        e.x("name", l, "", U, II, twice, II);
        e.x("name", l, "a.b", U, II, twice, II);
        e.x("name", l, "<init>", U, II, twice, II);
        e.x("name", l, "a/b", U, II, twice, II);
        e.x("name", l, "a;", U, II, twice, II);
        e.x("name", l, "a[", U, II, twice, II);
        e.x("name", l, "a<", U, II, twice, II);
        e.x("name", l, "a>", U, II, twice, II);
        e.x("name", l, "a b", U, II, twice, II);
        e.x("iface", l, "f", m(String.class), II, twice, II);
        e.x("iface", l, "f", m(I), II, twice, II);
        e.x("iface", l, "f", m(Abs.class), II, twice, II);
        e.x("iface", l, "f", m(void.class), II, twice, II);
        e.x("iface", l, "f", m(Def[].class), II, twice, II);
        e.x("kind", l, "applyAsInt", U, II, MethodHandles.identity(I), II);
        e.x("kind", l, "applyAsInt", U, II, twice.asType(m(I, short.class)), II);
        e.x("kind", l, "applyAsInt", m(IntUnaryOperator.class, T), II, l.findGetter(T, "field", I), II);
        e.x("kind", l, "applyAsInt", U, II, l.findVarHandle(T, "field", I).toMethodHandle(VarHandle.AccessMode.GET), II);
        e.x("kind", l, "applyAsInt", U, II, MethodHandles.constant(I, 3), II);
        e.x("vara", l, "apply", F, OO, l.findStatic(T, "many", m(O, Object[].class)), OO);
        e.x("vara", l, "apply", F, OO, l.findStatic(T, "many", m(O, Object[].class)), m(O, Object[].class));
        e.x("num", l, "applyAsInt", U, II, join, II);
        e.x("num", l, "applyAsInt", m(IntUnaryOperator.class, I), II, twice, II);
        e.x("num", l, "apply", F, OO, boxed, m(O));
        e.x("num", l, "apply", F, m(O), boxed, m(Integer.class, Integer.class));
        e.x("num", l, "apply", F, OO, nothing, OO);
        e.x("num", l, "applyAsInt", U, II, inst, II);
        e.x("num", l, "applyAsInt", m(IntUnaryOperator.class, T, I), II, inst, II);
        e.x("num", l, "apply", F, OO, l.findConstructor(T, m(void.class)), OO);
        e.x("num", l, "apply", F, OO, l.findVirtual(List.class, "get", m(O, I)), OO);
        e.x("num", l, "apply", F, OO, l.findSpecial(T, "inst", m(I, I), T), OO);
        e.x("num", l, "run", m(Runnable.class), m(void.class), len, m(void.class));
        e.x("num", l, "get", m(Supplier.class), m(O), l.findVirtual(List.class, "size", m(I)), m(O));
        e.x("ord", p, "<", m(I), II, MethodHandles.identity(I), OO);
        e.x("ord", l, "<", m(I), II, MethodHandles.identity(I), OO);
        e.x("ord", l, "f", m(I), II, MethodHandles.identity(I), OO);
        e.x("ord", l, "f", m(Def.class, I), OO, join, m(O));
        e.x("ord", l, "apply", m(Function.class, O), OO, join, m(O));
        e.x("ord", l, "apply", m(Function.class, O, long.class), OO, join, m(I, I));
        e.x("ord", l, "<", m(I), II, twice, II);
        e.x("ord", l, "<", F, OO, join, OO);
        e.x("ord", l, "f", m(I), II, join, II);
        e.x("ord", l, "f", m(I), II, l.findGetter(T, "field", I), II);
        G2 gg = (n, f, r) -> t(n, () -> LambdaMetafactory.altMetafactory(l, "apply", f, r).type());
        gg.x("ord", F, OO, join, OO, 2, 1, String.class);
        gg.x("ord", m(I), OO, twice, II, 2, 1, String.class);
        gg.x("ord", F, OO, join, OO, 4, 1, m(I));
        gg.x("ord", F, OO, twice, OO, 4, 1, m(I));
        gg.x("ord", F, OO, twice, OO, 2, 1, String.class);
        gg.x("alo", F, OO, l.findStatic(T, "any", m(O, O)), OO, 4, 2, m(String.class, I), m(I, String.class));
        gg.x("alo", F, OO, l.findStatic(T, "any", m(O, O)), OO, 4, 2, m(String.class, O), m(O, String.class));
        t("rn", () -> ((ToIntFunction) LambdaMetafactory.metafactory(l, "applyAsInt", m(ToIntFunction.class), m(I, O), l.findStatic(T, "num", m(Number.class,
                Number.class)), m(I, Number.class)).getTarget().invoke()).applyAsInt(4L));
        t("rn", () -> ((ToIntFunction) LambdaMetafactory.metafactory(l, "applyAsInt", m(ToIntFunction.class), m(I, O), l.findStatic(T, "num", m(Number.class,
                Number.class)), m(I, Number.class)).getTarget().invoke()).applyAsInt(null));
        t("rn", () -> ((ToIntFunction) LambdaMetafactory.metafactory(l, "applyAsInt", m(ToIntFunction.class), m(I, O), l.findStatic(T, "any", m(O, O)), m(I,
                O)).getTarget().invoke()).applyAsInt((short) 4));
        t("rn", () -> ((ToIntFunction) LambdaMetafactory.metafactory(l, "applyAsInt", m(ToIntFunction.class), m(I, O), l.findStatic(T, "any", m(O, O)), m(I,
                O)).getTarget().invoke()).applyAsInt("x"));
        MethodHandle num = l.findStatic(T, "num", m(Number.class, Number.class)), any = l.findStatic(T, "any", m(O, O)), lng = l.findStatic(T, "lng", m(Long.class,
                O)), chr = l.findStatic(T, "chr", m(char.class, short.class));
        class H {
            void x(String n, MethodType i, MethodHandle h, MethodType y, Object v) {
                t(n, () -> {
                    Object o = ((Function) LambdaMetafactory.metafactory(l, "apply", m(Function.class), OO, h, y).getTarget().invoke()).apply(v);
                    return o == null ? o : o + o.getClass().getSimpleName();
                });
            }
        }
        H z = new H();
        for (Object v : new Object[] {1, 2L, "s", null, 'c', 1.5}) {
            z.x("run", OO, num, m(O, Number.class), v);
            z.x("run", OO, num, m(Integer.class, Number.class), v);
            z.x("run", OO, any, m(String.class, O), v);
            z.x("run", OO, any, m(Integer.class, O), v);
            z.x("run", OO, any, m(O, String.class), v);
            z.x("run", OO, lng, m(Long.class, O), v);
            z.x("run", OO, lng, m(Number.class, O), v);
            z.x("run", OO, lng, m(Comparable.class, O), v);
            z.x("run", OO, chr, m(Character.class, Short.class), v);
            z.x("run", OO, twice, m(Integer.class, Short.class), (short) 3);
            z.x("run", OO, twice, m(O, Character.class), v);
            z.x("run", OO, len, m(O, String.class), v);
            z.x("run", OO, l.findVirtual(Comparable.class, "compareTo", m(I, O)).asType(m(I, Comparable.class, O)), OO, v);
        }
        for (MethodHandle k : new MethodHandle[] {any, lng, num}) {
            t("ri", () -> ((IntUnaryOperator) LambdaMetafactory.metafactory(l, "applyAsInt", m(IntUnaryOperator.class), II, k, II).getTarget().invoke()).applyAsInt(5));
            t("rl", () -> ((IntToLongFunction) LambdaMetafactory.metafactory(l, "applyAsLong", m(IntToLongFunction.class), m(long.class, I), k, m(long.class,
                    I)).getTarget().invoke()).applyAsLong(5));
            t("rd", () -> ((IntToDoubleFunction) LambdaMetafactory.metafactory(l, "applyAsDouble", m(IntToDoubleFunction.class), m(double.class, I), k,
                    m(double.class, I)).getTarget().invoke()).applyAsDouble(5));
            t("rb", () -> ((IntPredicate) LambdaMetafactory.metafactory(l, "test", m(IntPredicate.class), m(boolean.class, I), k, m(boolean.class,
                    I)).getTarget().invoke()).test(5));
        }
        e.x("cap", l, "apply", m(Function.class, O, I), OO, join, OO);
        e.x("cap", l, "apply", m(Function.class, String.class, Integer.class), OO, join, OO);
        e.x("cap", l, "apply", m(Function.class, String.class, long.class), OO, join, OO);
        e.x("cap", l, "applyAsInt", m(IntUnaryOperator.class, String.class), II, inst, II);
        e.x("cap", l, "applyAsInt", m(IntUnaryOperator.class, O), II, inst, II);
        e.x("cap", l, "applyAsInt", m(IntUnaryOperator.class, I), II, inst, II);
        Class<?>[] some = {
            I, long.class, short.class, char.class, boolean.class, double.class, Integer.class, Long.class, Number.class, O, String.class, void.class, Comparable.class
        };
        MethodHandle[] hs = {
            twice, boxed, l.findStatic(T, "wide", m(long.class, I)), l.findStatic(T, "is", m(boolean.class, O)), len, l.findStatic(T, "num", m(Number.class,
                    Number.class)), l.findStatic(T, "any", m(O, O)), l.findStatic(T, "chr", m(char.class, short.class))
        };
        for (MethodHandle h : hs) for (Class<?> x : some) {
            if (x != void.class) {
                e.x("arg " + x.getSimpleName(), l, "apply", F, OO, h, m(h.type().returnType(), x));
                e.x("arp " + x.getSimpleName(), l, "apply", F, m(h.type().returnType(), x), h, m(h.type().returnType(), x));
                e.x("arq " + x.getSimpleName(), l, "apply", F, m(h.type().returnType(), x), h, m(h.type().returnType(), h.type().parameterType(0)));
            }
            e.x("ret " + x.getSimpleName(), l, "apply", F, OO, h, m(x, h.type().parameterType(0)));
            e.x("rep " + x.getSimpleName(), l, "apply", F, m(x, O), h, m(h.type().returnType(), h.type().parameterType(0)));
            e.x("req " + x.getSimpleName(), l, "apply", F, m(x, h.type().parameterType(0)), h, m(x, h.type().parameterType(0)));
        }
        class G {
            void x(String n, String name, MethodType f, Object... r) {
                t(n, () -> {
                    Object o = LambdaMetafactory.altMetafactory(l, name, f, r).getTarget().invoke();
                    return Arrays.toString(o.getClass().getInterfaces()) + (o instanceof Gen g ? g.f(5) : "") + (o instanceof Function g ? g.apply(5) : "");
                });
            }
        }
        G g = new G();
        MethodType BB = m(Integer.class, Integer.class);
        g.x("alt", "apply", F, OO, boxed, BB, 0);
        g.x("alt", "apply", F, OO, boxed, BB, 2, 0);
        g.x("alt", "f", m(Sub.class), OO, boxed, BB, 4, 1, BB);
        class Both implements Gen<Object>, Mark {
            public Object f(Object o) {
                return o;
            }
        }
        System.out.println(new Both().f(1));
        g.x("alt", "f", m(Gen.class), OO, boxed, BB, 2, 1, Mark.class);
        g.x("alt", "f", m(Gen.class), OO, boxed, BB, 6, 1, Mark.class, 1, BB);
        g.x("bad", "apply", F);
        g.x("bad", "apply", F, OO);
        g.x("bad", "apply", F, OO, boxed, BB);
        g.x("bad", "apply", F, OO, boxed, BB, 2);
        g.x("bad", "apply", F, OO, boxed, BB, 2, 1);
        g.x("bad", "apply", F, OO, boxed, BB, 2, -1);
        g.x("bad", "apply", F, OO, boxed, BB, 2, 2, Mark.class);
        g.x("bad", "apply", F, OO, boxed, BB, 2, 1, "x");
        g.x("bad", "apply", F, OO, boxed, BB, 2, 1, String.class);
        g.x("bad", "apply", F, OO, boxed, BB, 4, 1);
        g.x("bad", "apply", F, OO, boxed, BB, 4, 1, m(I));
        g.x("bad", "apply", F, OO, boxed, BB, 0, 1);
        g.x("bad", "apply", F, OO, boxed, BB, 8);
        g.x("bad", "apply", F, "x", boxed, BB, 0);
        g.x("bad", "apply", F, OO, boxed, BB, "0");
        g.x("bad", "apply", F, (Object[]) null);
        g.x("bad", "apply", F, null, boxed, BB, 0);
        g.x("bad", "apply", F, OO, null, BB, 0);
        g.x("bad", "apply", F, OO, boxed, null, 0);
        g.x("bad", "apply", F, OO, boxed, BB, 2, 1, null);
        g.x("bad", "apply", F, OO, boxed, BB, null);
        g.x("bad", "apply", F, OO, boxed, BB, 4, 1, null);
        t("flag", () -> LambdaMetafactory.FLAG_SERIALIZABLE + " " + LambdaMetafactory.FLAG_MARKERS + " " + LambdaMetafactory.FLAG_BRIDGES);
        t("alt", () -> LambdaMetafactory.altMetafactory(null, "x", F, OO, boxed, BB, 0));
        t("alt", () -> LambdaMetafactory.altMetafactory(l, null, F, OO, boxed, BB, 0));
        t("alt", () -> LambdaMetafactory.altMetafactory(l, "x", null, OO, boxed, BB, 0));
    }
}
