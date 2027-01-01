package com.example;

import java.lang.invoke.*;
import java.util.*;

/** Instructions invokedynamic and ldc as no javac writes them; Gen.java makes them. */
public class Main {
    interface A {
        Object r() throws Throwable;
    }
    public enum Color {
        RED, BLUE;
    }
    static Throwable last;

    static void t(String n, A a) {
        for (int k = 0; k < 2; k++) try {
            Object o = a.r();
            System.out.println(n + " " + (o instanceof int[] i ? Arrays.toString(i) : o));
        } catch (Throwable x) {
            System.out.print((n + " ! " + x).replaceAll("@[0-9a-f]+", "@"));
            for (Throwable c = x.getCause(); c != null; c = c.getCause()) System.out.print((" / " + c).replaceAll("@[0-9a-f]+", "@"));
            System.out.println(k == 1 ? x == last ? " same" : "" : "");
            last = x;
        }
    }
    public static int count = 5;
    static final int N = 17;

    static int add(int a, int b) {
        return a + b;
    }

    static double wide(long l, double d, String s, float f) {
        return l + d + s.length() + f;
    }

    static void nothing(Object o) {
        System.out.println("nothing " + o);
    }

    static int[] arrays(int[] a, String[][] s) {
        return new int[] {a.length, s.length};
    }

    static char small(byte b, short s, char c, boolean z) {
        return (char) (b + s + c + (z ? 1 : 0));
    }

    static void throwing(int i) throws Exception {
        throw new java.io.IOException("t" + i);
    }
    private static int hiddenField = 1;
    private static int hid() {
        return 1;
    }

    static CallSite find(MethodHandles.Lookup l, String n, MethodType t) throws Exception {
        System.out.println("find " + l + " " + n + " " + t);
        return new ConstantCallSite(MethodHandles.lookup().findStatic(Main.class, n, t));
    }

    static CallSite many(MethodHandles.Lookup l, String n, MethodType t, Object... a) {
        System.out.println("many " + Arrays.toString(a));
        List<String> s = new ArrayList<>();
        for (Object o : a) s.add(o.getClass().getSimpleName());
        return new ConstantCallSite(MethodHandles.constant(String.class, a.length + ""));
    }

    static CallSite typed(MethodHandles.Lookup l, String n, MethodType t, int i, long j, Object o, int... r) {
        return new ConstantCallSite(MethodHandles.constant(String.class, i + " " + j + " " + o + Arrays.toString(r)));
    }

    static CallSite bad(MethodHandles.Lookup l, String n, MethodType t, String how) throws Exception {
        System.out.println("bad " + how);
        switch (how) {
            case "checked": throw new java.io.IOException("io");
            case "unchecked": throw new IllegalStateException("ise");
            case "error": throw new AssertionError("ae");
            case "linkage": throw new NoSuchMethodError("nsme");
            case "bme": throw new BootstrapMethodError("mine");
            case "nul": return null;
            default: return new ConstantCallSite(MethodHandles.constant(long.class, 1L));
        }
    }

    static Object object(Object... a) {
        System.out.println("object " + a.length);
        return "s";
    }

    static Object objectSite(Object a, Object b, Object c) {
        return new ConstantCallSite(MethodHandles.constant(int.class, 77));
    }

    static CallSite inArray(Object... a) {
        return new ConstantCallSite(MethodHandles.constant(String.class, a.length + " " + a[1] + a[3] + a[4]));
    }
    private static CallSite hidden(MethodHandles.Lookup l, String n, MethodType t) {
        return null;
    }
    static MutableCallSite site;

    static CallSite changing(MethodHandles.Lookup l, String n, MethodType t) {
        return site = new MutableCallSite(MethodHandles.constant(int.class, 1));
    }

    static class Made extends ConstantCallSite {
        int field = 3;
        final int fixed = 4;
        private Made(int i) {
            super(MethodHandles.constant(int.class, i));
        }
        Made(MethodHandles.Lookup l, String n, MethodType t) {
            super(MethodHandles.constant(int.class, 42));
        }
    }

    static int seven(MethodHandles.Lookup l, String n, Class<?> c) {
        System.out.println("seven " + l + n + c);
        return 7;
    }

    static long big(MethodHandles.Lookup l, String n, Class<?> c) {
        return 1L << 40;
    }

    static Object any(MethodHandles.Lookup l, String n, Class<?> c, Object... a) throws Exception {
        System.out.println("any " + n);
        switch (n) {
            case "byte": return (byte) 9;
            case "null": return null;
            case "throws": throw new java.io.IOException("x");
            case "error": throw new AssertionError("e");
            case "args": return Arrays.toString(a);
            default: return 1.5;
        }
    }

    public static void main(String[] q) throws Throwable {
        t("plain", () -> Sites.plain(1, 2));
        t("twice", () -> Sites.twice(3, 4));
        t("wide", () -> Sites.wide(1L, 2.5, "abc", 1f));
        t("nothing", () -> {
            Sites.nothing("n");
            return 0;
        });
        t("arrays", () -> Sites.arrays(new int[3], new String[2][]));
        t("small", () -> Sites.small((byte) 1, (short) 2, 'a', true));
        t("many", () -> Sites.many());
        t("none", () -> Sites.none());
        t("typed", () -> Sites.typed());
        t("widened", () -> Sites.widened());
        t("badType", () -> Sites.badType());
        t("badCount", () -> Sites.badCount());
        t("fixedCount", () -> Sites.fixedCount(1, 2));
        t("checked", () -> Sites.checked());
        t("unchecked", () -> Sites.unchecked());
        t("error", () -> Sites.error());
        t("nul", () -> Sites.nul());
        t("wrong", () -> Sites.wrong());
        t("linkage", () -> Sites.linkage());
        t("bme", () -> Sites.bme());
        t("object", () -> Sites.object());
        t("objectSite", () -> Sites.objectSite());
        t("made", () -> Sites.made());
        t("changing", () -> {
            int a = Sites.changing();
            site.setTarget(MethodHandles.constant(int.class, 2));
            return a + " " + Sites.changing();
        });
        t("throwing", () -> {
            Sites.throwing(4);
            return 0;
        });
        t("missing", () -> Sites.missing());
        t("hidden", () -> Sites.hidden());
        t("notStatic", () -> Sites.notStatic());
        t("hiddenBsm", () -> Sites.hiddenBsm());
        t("noBsm", () -> Sites.noBsm());
        t("inArray", () -> Sites.inArray());
        t("join", () -> Sites.join(6));
        t("joinCount", () -> Sites.joinCount(6));
        t("joinResult", () -> Sites.joinResult(6));
        t("joinAll", () -> Sites.joinAll(6, 7L, "q"));
        t("c0", () -> Sites.c0());
        t("c1", () -> Sites.c1());
        t("c2", () -> Sites.c2());
        t("cLong", () -> Sites.cLong());
        t("cDouble", () -> Sites.cDouble());
        t("cByte", () -> Sites.cByte());
        t("cBad", () -> Sites.cBad());
        t("cNullText", () -> Sites.cNullText());
        t("cBadText", () -> Sites.cBadText());
        t("cThrows", () -> Sites.cThrows());
        t("cError", () -> Sites.cError());
        t("cObject", () -> Sites.cObject() + " " + (Sites.cObject() == Sites.cObject()));
        t("bNull", () -> Sites.bNull());
        t("bPrimitive", () -> Sites.bPrimitive());
        t("bEnum", () -> Sites.bEnum());
        t("bEnumBad", () -> Sites.bEnumBad());
        t("bStatic", () -> Sites.bStatic());
        t("bStaticOwn", () -> Sites.bStaticOwn());
        t("bStaticNot", () -> Sites.bStaticNot());
        t("bInvoke", () -> Sites.bInvoke());
        t("bArray", () -> Sites.bArray() + " " + (int) Sites.bArray().get(new int[] {8}, 0));
        t("bField", () -> (int) Sites.bField().get());
        t("bCast", () -> Sites.bCast());
        t("hStatic", () -> Sites.hStatic() + " " + (int) Sites.hStatic().invokeExact(5, 6) + " " + (Sites.hStatic() == Sites.hStatic()) + " "
                + (Sites.hStatic() == Sites.hStatic2()));
        t("hVirtual", () -> Sites.hVirtual() + " " + (int) Sites.hVirtual().invokeExact("four"));
        t("hInterface", () -> Sites.hInterface() + " " + (int) Sites.hInterface().invoke("four"));
        t("hNew", () -> Sites.hNew() + " " + Sites.hNew().invoke("sb"));
        Made m = new Made(null, null, null);
        t("hField", () -> {
            Sites.hPut().invoke(m, 11);
            return Sites.hPut() + " " + Sites.hGet() + " " + Sites.hGet().invoke(m);
        });
        t("hStaticField", () -> {
            Sites.hPutStatic().invoke(12);
            return Sites.hPutStatic() + " " + Sites.hGetStatic() + " " + Sites.hGetStatic().invoke() + count;
        });
        t("hVarargs", () -> Sites.hVarargs().isVarargsCollector() + " " + Sites.hVarargs().invoke(1, 2));
        t("hMissing", () -> Sites.hMissing());
        t("hNoField", () -> Sites.hNoField());
        t("hHidden", () -> Sites.hHidden());
        t("reveal", () -> MethodHandles.lookup().revealDirect(Sites.hStatic()));
        t("fStaticNot", () -> Sites.fStaticNot());
        t("fInstanceNot", () -> Sites.fInstanceNot());
        t("fFinal", () -> Sites.fFinal());
        t("fFinalOwn", () -> Sites.fFinalOwn());
        t("fHidden", () -> Sites.fHidden());
        t("mSpecialBad", () -> Sites.mSpecialBad());
        t("mAbstract", () -> Sites.mAbstract());
        t("mHiddenNew", () -> Sites.mHiddenNew());
        t("mSpecial", () -> Sites.mSpecial().type() + "");
        t("mExact", () -> Sites.mExact().type() + " " + Sites.mExact().invoke(Sites.hStatic(), 1, 2));
        t("mPlain", () -> Sites.mPlain().type() + " " + Sites.mPlain().invoke(Sites.hStatic(), (short) 1, (byte) 2));
        t("mVar", () -> Sites.mVar().type() + " " + Sites.mVar().invoke(Sites.bArray(), new int[] {6}, 0));
        t("mClone", () -> Sites.mClone().type() + "");
        t("tInt", () -> Sites.tInt() + " " + (Sites.tInt() == Sites.tInt2()) + " " + (Sites.tInt() == MethodType.methodType(int.class, int.class, int.class)));
        t("tMore", () -> Sites.tMore());
    }
}
