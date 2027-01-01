package com.example;

import java.lang.invoke.*;
import java.util.*;

/** Handles made of others. */
public class Main {
    interface Act {
        Object run() throws Throwable;
    }

    static void t(String n, Act c) {
        String s;
        try {
            Object o = c.run();
            s = n + " " + (o instanceof Object[] a ? Arrays.deepToString(a) : o instanceof int[] b ? Arrays.toString(b) : o == null ? "null" : o + ":"
                    + (o instanceof MethodHandle ? "" : o.getClass().getSimpleName()));
        } catch (Throwable e) {
            s = n + " ! " + e + (e.getCause() != null ? " / " + e.getCause() : "");
        }
        System.out.println(s.replaceAll("@[0-9a-f]+", "@"));
    }

    static MethodType mt(Class<?> r, Class<?>... p) {
        return MethodType.methodType(r, p);
    }

    static int add(int a, int b) {
        return a + b;
    }

    static String cat(String a, String b) {
        return a + b;
    }

    static String three(int a, String b, long c) {
        return a + b + c;
    }

    static void say(String s) {
        System.out.println("say " + s);
    }

    static int len(String s) {
        System.out.println("len " + s);
        return s.length();
    }

    static boolean pos(int a, int b) {
        return a > 0;
    }

    static boolean any() {
        return true;
    }

    static int boom(int a, int b) {
        throw new IllegalArgumentException("boom" + a);
    }

    static int saved(IllegalArgumentException e, int a) {
        System.out.println("caught " + e.getMessage());
        return -a;
    }

    static int fin(Throwable t, int r, int a) {
        System.out.println("finally " + t + " " + r + " " + a);
        return r + 1;
    }

    static void finv(Throwable t) {
        System.out.println("finv " + t);
    }

    static int zero(int n) {
        return 0;
    }

    static int step(int acc, int n) {
        return acc + n;
    }

    static boolean less(int acc, int n) {
        return acc < n * 3;
    }

    static int body(int acc, int i, int n) {
        return acc * 2 + i;
    }

    static int count(int n) {
        return n;
    }

    static String each(String acc, String e, List<String> l) {
        return acc + e;
    }

    static String init(List<String> l) {
        return ">";
    }

    static void prt(int i) {
        System.out.println("i" + i);
    }

    static boolean lt(int i) {
        return i < 3;
    }

    static int inc(int i) {
        return i + 1;
    }

    static String dflt(int i, String s) {
        return "d" + i + s;
    }

    static String c0(int i, String s) {
        return "zero" + s;
    }

    static String c1(int i, String s) {
        return "one" + s;
    }

    public static void main(String[] a) throws Throwable {
        Loops.main(a);
        Counted.main(a);
        MethodHandles.Lookup l = MethodHandles.lookup();
        Map<String, MethodHandle> h = new HashMap<>();
        for (java.lang.reflect.Method m : Main.class.getDeclaredMethods()) if (!m.isSynthetic()) h.put(m.getName(), l.unreflect(m));
        MethodHandle add = h.get("add"), cat = h.get("cat"), three = h.get("three"), say = h.get("say"), len = h.get("len"), boom = h.get("boom");
        t("const", () -> MethodHandles.constant(int.class, 5).invoke());
        t("const", () -> MethodHandles.constant(int.class, (byte) 5).invoke());
        t("const", () -> MethodHandles.constant(int.class, 5L));
        t("const", () -> MethodHandles.constant(int.class, null));
        t("const", () -> MethodHandles.constant(String.class, "a").type());
        t("const", () -> MethodHandles.constant(String.class, 1));
        t("const", () -> MethodHandles.constant(String.class, null).invoke());
        t("const", () -> MethodHandles.constant(void.class, null));
        t("const", () -> MethodHandles.constant(boolean.class, true).invoke());
        t("const", () -> MethodHandles.constant(boolean.class, 1));
        t("const", () -> MethodHandles.constant(null, 1));
        t("const", () -> MethodHandles.constant(long.class, 'a').invoke());
        t("id", () -> MethodHandles.identity(int.class).invoke(4));
        t("id", () -> MethodHandles.identity(String.class).type());
        t("id", () -> MethodHandles.identity(void.class));
        t("id", () -> MethodHandles.identity(null));
        t("zero", () -> MethodHandles.zero(int.class).invoke());
        t("zero", () -> MethodHandles.zero(String.class).invoke());
        t("zero", () -> MethodHandles.zero(void.class).type());
        t("zero", () -> MethodHandles.zero(char.class).type());
        t("empty", () -> MethodHandles.empty(mt(long.class, String.class)).invoke("a"));
        t("empty", () -> MethodHandles.empty(mt(void.class, int.class)).type());
        t("empty", () -> MethodHandles.empty(null));
        t("ins", () -> MethodHandles.insertArguments(three, 1, "x", 2L).invoke(1));
        t("ins", () -> MethodHandles.insertArguments(three, 0, 1).type());
        t("ins", () -> MethodHandles.insertArguments(three, 0, "x"));
        t("ins", () -> MethodHandles.insertArguments(three, 1, 5));
        t("ins", () -> MethodHandles.insertArguments(three, 0, (Object) null));
        t("ins", () -> MethodHandles.insertArguments(three, 2, 5).invoke(1, "b"));
        t("ins", () -> MethodHandles.insertArguments(three, 3, 5));
        t("ins", () -> MethodHandles.insertArguments(three, -1));
        t("ins", () -> MethodHandles.insertArguments(three, 4));
        t("ins", () -> MethodHandles.insertArguments(three, 0) == three);
        t("ins", () -> MethodHandles.insertArguments(three, 0, 1, "b", 3L, 4));
        t("ins", () -> MethodHandles.insertArguments(null, 0));
        t("ins", () -> MethodHandles.insertArguments(three, 0, (Object[]) null));
        t("ins", () -> MethodHandles.insertArguments(three, 0, (short) 3).invoke("b", 1L));
        t("drop", () -> MethodHandles.dropArguments(add, 1, String.class, long.class).type());
        t("drop", () -> MethodHandles.dropArguments(add, 1, String.class).invoke(1, "s", 2));
        t("drop", () -> MethodHandles.dropArguments(add, 3, String.class));
        t("drop", () -> MethodHandles.dropArguments(add, -1, String.class));
        t("drop", () -> MethodHandles.dropArguments(add, 2, List.of(int.class)).invoke(1, 2, 3));
        t("drop", () -> MethodHandles.dropArguments(add, 0, void.class));
        t("drop", () -> MethodHandles.dropArguments(add, 0) == add);
        t("drop", () -> MethodHandles.dropArguments(add, 0, (Class<?>) null));
        t("match", () -> MethodHandles.dropArgumentsToMatch(add, 0, List.of(String.class, int.class, int.class, long.class), 1).type());
        t("match", () -> MethodHandles.dropArgumentsToMatch(add, 1, List.of(String.class, int.class, long.class), 1).type());
        t("match", () -> MethodHandles.dropArgumentsToMatch(add, 1, List.of(String.class, int.class, long.class), 0));
        t("match", () -> MethodHandles.dropArgumentsToMatch(add, 3, List.of(String.class), 0));
        t("match", () -> MethodHandles.dropArgumentsToMatch(add, 0, List.of(String.class), 2));
        t("match", () -> MethodHandles.dropArgumentsToMatch(add, 0, List.of(int.class), 0));
        t("dret", () -> MethodHandles.dropReturn(add).type());
        t("dret", () -> MethodHandles.dropReturn(say).type());
        t("filt", () -> MethodHandles.filterArguments(add, 0, len, null).invoke("abc", 1));
        t("filt", () -> MethodHandles.filterArguments(add, 0, len, len).invoke("abc", "de"));
        t("filt", () -> MethodHandles.filterArguments(add, 1, len, len));
        t("filt", () -> MethodHandles.filterArguments(cat, 0, len));
        t("filt", () -> MethodHandles.filterArguments(add, 0, add));
        t("filt", () -> MethodHandles.filterArguments(add, 3));
        t("filt", () -> MethodHandles.filterArguments(add, 0) == add);
        t("filt", () -> MethodHandles.filterArguments(add, 0, say));
        t("filt", () -> MethodHandles.filterArguments(add, -1, len));
        t("filt", () -> MethodHandles.filterArguments(add, 0, (MethodHandle[]) null));
        t("coll", () -> MethodHandles.collectArguments(add, 0, add).invoke(1, 2, 3));
        t("coll", () -> MethodHandles.collectArguments(add, 1, say).invoke(1, "s", 3));
        t("coll", () -> MethodHandles.collectArguments(add, 1, len).type());
        t("coll", () -> MethodHandles.collectArguments(cat, 0, len));
        t("coll", () -> MethodHandles.collectArguments(add, 2, len));
        t("coll", () -> MethodHandles.collectArguments(add, 2, say).type());
        t("coll", () -> MethodHandles.collectArguments(add, 3, say));
        t("fret", () -> MethodHandles.filterReturnValue(cat, len).invoke("a", "b"));
        t("fret", () -> MethodHandles.filterReturnValue(add, len));
        t("fret", () -> MethodHandles.filterReturnValue(cat, say).invoke("a", "b"));
        t("fret", () -> MethodHandles.filterReturnValue(say, h.get("any")).invoke("z"));
        t("fret", () -> MethodHandles.filterReturnValue(say, len));
        t("fret", () -> MethodHandles.filterReturnValue(add, h.get("any")));
        t("fold", () -> MethodHandles.foldArguments(three.asType(mt(String.class, int.class, String.class, long.class)), len).invoke("abc", 5L));
        t("fold", () -> MethodHandles.foldArguments(cat, say).invoke("a", "b"));
        t("fold", () -> MethodHandles.foldArguments(add, len));
        t("fold", () -> MethodHandles.foldArguments(add, 1, h.get("inc")));
        t("fold", () -> MethodHandles.foldArguments(h.get("body"), 1, h.get("inc")).invoke(1, 5));
        t("fold", () -> MethodHandles.foldArguments(add, 3, say));
        t("fold", () -> MethodHandles.foldArguments(add, h.get("lt")));
        t("guard", () -> MethodHandles.guardWithTest(h.get("pos"), add, boom).invoke(1, 2));
        t("guard", () -> MethodHandles.guardWithTest(h.get("pos"), add, boom).invoke(-1, 2));
        t("guard", () -> MethodHandles.guardWithTest(h.get("any"), add, boom).invoke(-1, 2));
        t("guard", () -> MethodHandles.guardWithTest(h.get("pos"), add, cat));
        t("guard", () -> MethodHandles.guardWithTest(len, cat, cat));
        t("guard", () -> MethodHandles.guardWithTest(h.get("pos"), cat, cat));
        t("guard", () -> MethodHandles.guardWithTest(null, cat, cat));
        t("catch", () -> MethodHandles.catchException(boom, IllegalArgumentException.class, h.get("saved")).invoke(4, 5));
        t("catch", () -> MethodHandles.catchException(boom, IllegalStateException.class, MethodHandles.dropArguments(MethodHandles.constant(int.class, 9), 0,
                IllegalStateException.class)).invoke(4, 5));
        t("catch", () -> MethodHandles.catchException(add, IllegalArgumentException.class, h.get("saved")).invoke(4, 5));
        t("catch", () -> MethodHandles.catchException(boom, RuntimeException.class, h.get("saved")));
        t("catch", () -> MethodHandles.catchException(boom, RuntimeException.class, cat));
        t("catch", () -> MethodHandles.catchException(boom, RuntimeException.class, h.get("any")));
        t("catch", () -> MethodHandles.catchException(boom, null, h.get("saved")));
        t("throw", () -> MethodHandles.throwException(int.class, IllegalStateException.class).invoke(new IllegalStateException("t")));
        t("throw", () -> MethodHandles.throwException(int.class, IllegalStateException.class).type());
        t("throw", () -> MethodHandles.throwException(void.class, Throwable.class).invoke((Throwable) null));
        t("throw", () -> MethodHandles.throwException(int.class, (Class) String.class));
        t("fin", () -> MethodHandles.tryFinally(add, h.get("fin")).invoke(1, 2));
        t("fin", () -> MethodHandles.tryFinally(boom, h.get("fin")).invoke(1, 2));
        t("fin", () -> MethodHandles.tryFinally(say, h.get("finv")).invoke("q"));
        t("fin", () -> MethodHandles.tryFinally(add, h.get("finv")));
        t("fin", () -> MethodHandles.tryFinally(add, add));
        t("fin", () -> MethodHandles.tryFinally(add, MethodHandles.dropArguments(h.get("add"), 0, String.class)));
        t("perm", () -> MethodHandles.permuteArguments(add, mt(int.class, int.class), 0, 0).invoke(4));
        t("perm", () -> MethodHandles.permuteArguments(cat, mt(String.class, String.class, int.class, String.class), 2, 0).invoke("a", 1, "b"));
        t("perm", () -> MethodHandles.permuteArguments(cat, mt(String.class, String.class), 0));
        t("perm", () -> MethodHandles.permuteArguments(cat, mt(String.class, String.class), 0, 1));
        t("perm", () -> MethodHandles.permuteArguments(cat, mt(String.class, String.class), 0, -1));
        t("perm", () -> MethodHandles.permuteArguments(cat, mt(String.class, int.class, String.class), 0, 1));
        t("perm", () -> MethodHandles.permuteArguments(cat, mt(int.class, String.class, String.class), 0, 1));
        t("perm", () -> MethodHandles.permuteArguments(cat, cat.type(), 0, 1) == cat);
        t("perm", () -> MethodHandles.permuteArguments(cat, cat.type(), (int[]) null));
        t("exp", () -> MethodHandles.explicitCastArguments(add, mt(byte.class, long.class, double.class)).invoke(1L << 33 | 5, 250.7));
        t("exp", () -> MethodHandles.explicitCastArguments(add, mt(boolean.class, Object.class, boolean.class)).invoke((Object) 1, true));
        t("exp", () -> MethodHandles.explicitCastArguments(add, mt(char.class, Object.class, Object.class)).invoke((Object) null, (Object) 65.9));
        t("exp", () -> MethodHandles.explicitCastArguments(add, mt(String.class, int.class, int.class)));
        t("exp", () -> MethodHandles.explicitCastArguments(add, mt(Object.class, int.class, int.class)).invoke(1, 2));
        t("exp", () -> MethodHandles.explicitCastArguments(cat, mt(Object.class, Object.class, Object.class)).invoke((Object) "a", (Object) "b"));
        t("exp", () -> MethodHandles.explicitCastArguments(cat, mt(Object.class, Object.class, Object.class)).invoke((Object) 1, (Object) "b"));
        t("exp", () -> MethodHandles.explicitCastArguments(add, mt(int.class, int.class)));
        t("exp", () -> MethodHandles.explicitCastArguments(add, mt(int.class, Object.class, int.class)).invoke((Object) "s", 1));
        t("exp", () -> MethodHandles.explicitCastArguments(say, mt(int.class, String.class)).invoke("v"));
        t("exp", () -> MethodHandles.explicitCastArguments(cat, mt(Object.class, Runnable.class, Object.class)).type());
        t("exp", () -> MethodHandles.explicitCastArguments(add, add.type()) == add);
        t("exp", () -> MethodHandles.explicitCastArguments(add, mt(long.class, Object.class, Character.class)).invoke((Object) true, 'a'));
        t("loop", () -> MethodHandles.whileLoop(h.get("zero"), h.get("less"), h.get("step")).invoke(4));
        t("loop", () -> MethodHandles.doWhileLoop(h.get("zero"), h.get("step"), h.get("less")).invoke(4));
        t("loop", () -> MethodHandles.countedLoop(h.get("count"), h.get("zero"), h.get("body")).invoke(5));
        t("loop", () -> MethodHandles.countedLoop(h.get("zero"), h.get("count"), h.get("zero"), h.get("body")).invoke(5));
        t("loop", () -> MethodHandles.iteratedLoop(null, h.get("init"), h.get("each")).invoke(List.of("a", "b")));
        t("loop", () -> MethodHandles.iteratedLoop(null, h.get("init"), h.get("each")).type());
        t("loop", () -> MethodHandles.countedLoop(MethodHandles.constant(int.class, 3), null, h.get("prt")).invoke());
        t("loop", () -> MethodHandles.whileLoop(null, h.get("lt"), h.get("inc")).invoke());
        t("loop", () -> MethodHandles.whileLoop(null, null, h.get("inc")));
        t("loop", () -> MethodHandles.whileLoop(null, h.get("lt"), null));
        t("loop", () -> MethodHandles.whileLoop(h.get("any"), h.get("lt"), h.get("inc")));
        t("loop", () -> MethodHandles.countedLoop(h.get("any"), null, h.get("prt")));
        t("loop", () -> MethodHandles.loop(new MethodHandle[] {null, h.get("inc"), h.get("lt"), MethodHandles.identity(int.class)}).invoke());
        t("loop", () -> MethodHandles.loop());
        t("loop", () -> MethodHandles.loop((MethodHandle[][]) null));
        t("loop", () -> MethodHandles.loop(new MethodHandle[] {null, h.get("inc"), null, null}));
        t("loop", () -> MethodHandles.loop(new MethodHandle[] {null, h.get("inc"), h.get("lt"), null, null}));
        t("loop", () -> MethodHandles.loop(new MethodHandle[] {h.get("any"), h.get("inc"), h.get("lt")}));
        t("loop", () -> MethodHandles.loop(new MethodHandle[] {null, h.get("inc")}, new MethodHandle[] {null, null, h.get("lt"), h.get("inc")}).invoke());
        t("loop", () -> MethodHandles.loop((MethodHandle[]) null));
        t("sw", () -> MethodHandles.tableSwitch(h.get("dflt"), h.get("c0"), h.get("c1")).invoke(1, "s"));
        t("sw", () -> MethodHandles.tableSwitch(h.get("dflt"), h.get("c0"), h.get("c1")).invoke(-1, "s"));
        t("sw", () -> MethodHandles.tableSwitch(h.get("dflt")));
        t("sw", () -> MethodHandles.tableSwitch(cat, cat));
        t("sw", () -> MethodHandles.tableSwitch(h.get("dflt"), cat));
        t("sw", () -> MethodHandles.tableSwitch(h.get("dflt"), (MethodHandle) null));
        t("sw", () -> MethodHandles.tableSwitch(null, cat));
        t("arr", () -> ((int[]) MethodHandles.arrayConstructor(int[].class).invoke(3)).length);
        t("arr", () -> MethodHandles.arrayConstructor(int[].class).invoke(-3));
        t("arr", () -> MethodHandles.arrayConstructor(int.class));
        t("arr", () -> MethodHandles.arrayConstructor(String[][].class).type());
        t("arr", () -> MethodHandles.arrayLength(int[].class).invoke(new int[2]));
        t("arr", () -> MethodHandles.arrayLength(int[].class).invoke((int[]) null));
        t("arr", () -> MethodHandles.arrayLength(String.class));
        t("arr", () -> MethodHandles.arrayElementGetter(int[].class).invoke(new int[] {4, 5}, 1));
        t("arr", () -> MethodHandles.arrayElementGetter(int[].class).invoke(new int[] {4, 5}, 2));
        t("arr", () -> MethodHandles.arrayElementGetter(String[].class).invoke((String[]) null, 2));
        t("arr", () -> {
            String[] s = {
                "a"
            };
            MethodHandles.arrayElementSetter(String[].class).invoke(s, 0, "b");
            return s;
        });
        t("arr", () -> MethodHandles.arrayElementSetter(Object[].class).invoke((Object[]) new String[1], 0, (Object) 1));
        t("arr", () -> MethodHandles.arrayElementSetter(byte[].class).type());
        t("arr", () -> MethodHandles.arrayElementSetter(Object.class));
        t("sprd", () -> MethodHandles.spreadInvoker(add.type(), 1).invoke(add, 1, new Object[] {2}));
        t("sprd", () -> MethodHandles.spreadInvoker(add.type(), 1).type());
        t("sprd", () -> MethodHandles.spreadInvoker(add.type(), 3));
        t("exi", () -> MethodHandles.exactInvoker(add.type()).invoke(add, 1, 2));
        t("exi", () -> MethodHandles.exactInvoker(add.type()).type());
        t("exi", () -> MethodHandles.exactInvoker(mt(long.class, int.class, int.class)).invoke(add, 1, 2));
        t("gen", () -> MethodHandles.invoker(mt(long.class, int.class, int.class)).invoke(add, 1, 2));
        t("gen", () -> MethodHandles.invoker(mt(long.class, int.class)).invoke(add, 1));
        t("site", () -> new ConstantCallSite(add).dynamicInvoker() == add);
        t("site", () -> {
            new ConstantCallSite(add).setTarget(add);
            return 1;
        });
        MutableCallSite s = new MutableCallSite(add.type());
        t("site", () -> s.dynamicInvoker().invoke(1, 2));
        t("site", () -> {
            s.setTarget(add);
            return s.dynamicInvoker().invoke(1, 2);
        });
        t("site", () -> {
            s.setTarget(cat);
            return 1;
        });
        t("site", () -> {
            s.setTarget(null);
            return 1;
        });
        t("site", () -> s.type() + " " + (s.getTarget() == add));
        t("site", () -> {
            MutableCallSite.syncAll(new MutableCallSite[] {s});
            MutableCallSite.syncAll(new MutableCallSite[0]);
            return 1;
        });
        t("site", () -> {
            MutableCallSite.syncAll(new MutableCallSite[] {null});
            return 1;
        });
        t("site", () -> new VolatileCallSite(add).getTarget() == add);
        t("site", () -> new MutableCallSite((MethodHandle) null));
        t("site", () -> new ConstantCallSite(null));
        SwitchPoint p = new SwitchPoint();
        MethodHandle g = p.guardWithTest(add, boom);
        t("sp", () -> g.invoke(1, 2));
        SwitchPoint.invalidateAll(new SwitchPoint[] {p});
        t("sp", () -> p.hasBeenInvalidated());
        t("sp", () -> g.invoke(1, 2));
        t("sp", () -> p.guardWithTest(add, cat));
        Comparator<String> cmp = MethodHandleProxies.asInterfaceInstance(Comparator.class, l.findVirtual(String.class, "compareTo", mt(int.class, String.class)));
        t("prox", () -> cmp.compare("a", "b"));
        t("prox", () -> MethodHandleProxies.isWrapperInstance(cmp) + " " + MethodHandleProxies.isWrapperInstance("x") + " "
                + MethodHandleProxies.wrapperInstanceType(cmp) + " " + MethodHandleProxies.wrapperInstanceTarget(cmp));
        t("prox", () -> MethodHandleProxies.asInterfaceInstance(String.class, add));
        t("prox", () -> MethodHandleProxies.asInterfaceInstance(List.class, add));
        t("prox", () -> {
            MethodHandleProxies.asInterfaceInstance(Runnable.class, MethodHandles.insertArguments(say, 0, "run")).run();
            return 1;
        });
        t("prox", () -> MethodHandleProxies.wrapperInstanceTarget("x"));
        t("prox", () -> {
            MethodHandleProxies.asInterfaceInstance(Runnable.class, MethodHandles.insertArguments(MethodHandles.throwException(void.class, Exception.class), 0,
                    new Exception("chk"))).run();
            return 1;
        });
    }
}
