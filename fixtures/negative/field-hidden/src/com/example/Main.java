package com.example;

/** Ops, which Gen.java writes, reads a public field of a class that only another package can see (JVMS 5.4.4). */
public final class Main {
    public static void main(String[] args) {
        System.out.println(Ops.call());
    }
}
