package com.example;

/** Ops, which Gen.java writes, calls clone of an array as a static method (JVMS 6.5). */
public final class Main {
    public static void main(String[] args) {
        System.out.println(Ops.call());
    }
}
