package com.example;

/** Ops, which Gen.java writes, calls an interface method for an object that does not implement the interface. The JVM checks that when it runs the call. */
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
        System.out.println(Ops.call(new Main()));
    }
}
