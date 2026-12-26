package com.example;

/** Ops, which Gen.java writes, casts an int (JVMS 4.10.1.9). */
public final class Main {
    public static void main(String[] args) {
        System.out.println(Ops.call());
    }
}
