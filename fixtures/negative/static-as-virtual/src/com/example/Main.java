package com.example;

/** Ops, which Gen.java writes, calls a static method with `invokevirtual` (JVMS 6.5). */
public final class Main {
    static int next() {
        return 1;
    }

    public static void main(String[] args) {
        System.out.println(Ops.call(new Main()));
    }
}
