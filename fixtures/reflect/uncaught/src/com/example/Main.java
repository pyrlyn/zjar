package com.example;

import java.lang.reflect.InvocationTargetException;

/** The traces of what a member throws. The one of the last exception has the methods below the call too. */
public final class Main {
    private final int size;

    Main(int size) {
        if (size < 0) throw new IllegalArgumentException("size " + size);
        this.size = size;
    }

    static void fail(String text) {
        throw new IllegalStateException(text);
    }

    static void trace(Throwable e) {
        for (StackTraceElement one : e.getStackTrace()) if (one.getClassName().startsWith("com.")) System.out.println("  " + one);
    }

    public static void main(String[] args) throws Throwable {
        try {
            Main.class.getDeclaredConstructor(int.class).newInstance(-1);
        } catch (InvocationTargetException e) {
            System.out.println(e.getCause());
            trace(e);
            trace(e.getCause());
        }
        try {
            Main.class.getDeclaredMethod("fail", String.class).invoke(null, "first");
        } catch (InvocationTargetException e) {
            System.out.println(e.getCause());
            trace(e);
            trace(e.getCause());
        }
        System.out.println(Main.class.getDeclaredConstructor(int.class).newInstance(1).size);
        try {
            Main.class.getDeclaredMethod("fail", String.class).invoke(null, "second");
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
