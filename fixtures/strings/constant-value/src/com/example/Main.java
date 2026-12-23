package com.example;

/** Ops, which Gen.java writes, reads constant fields that javac would copy, and has more constants than ldc can name. */
public final class Main {
    public static void main(String[] args) {
        System.out.println(Ops.get());
        System.out.println(Ops.get() == Ops.name() ? 1 : 0);
        System.out.println(Ops.name() == "Gr\u00fc\u00dfe\0" ? 1 : 0);
        System.out.println(Ops.plain());
    }
}
