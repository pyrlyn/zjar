package com.example;

/** Ops, which Gen.java writes, calls the protected method for an object that is not its own (JVMS 4.10.1.8). */
public final class Main {
    public static void main(String[] args) {
        System.out.println(Ops.call(new Ops()));
    }
}
