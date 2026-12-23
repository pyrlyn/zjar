package com.example;

/** Ops, which Gen.java writes, calls a static method of an interface as if that were a class (JVMS 5.4.3.3). */
public final class Main {
    interface Source {
        static int next() {
            return 1;
        }
    }

    public static void main(String[] args) {
        System.out.println(Ops.call());
    }
}
