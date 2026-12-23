package com.example;

/** Ops, which Gen.java writes, names a class in `invokeinterface` (JVMS 5.4.3.4). */
public final class Main {
    interface Source {
        int next();
    }

    static final class One implements Source {
        public int next() {
            return 1;
        }
    }

    public static void main(String[] args) {
        System.out.println(Ops.call(new One()));
    }
}
