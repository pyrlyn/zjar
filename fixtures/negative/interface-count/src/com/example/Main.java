package com.example;

/** Ops, which Gen.java writes, has an `invokeinterface` whose count is not the size of the arguments (JVMS 4.9.1). */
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
