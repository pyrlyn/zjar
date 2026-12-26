package com.example;

/** Ops, which Gen.java writes, overrides the final method. No call names it. */
public class Main {
    final int fixed() {
        return 1;
    }

    int free() {
        return 2;
    }

    static int run(Main object) {
        return object.free();
    }

    public static void main(String[] args) {
        System.out.println(run(new Ops()));
    }
}
