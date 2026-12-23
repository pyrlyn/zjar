package com.example;

/** Ops, which Gen.java writes, calls hashCode of Object with the class of an array. */
public final class Main {
    public static void main(String[] args) {
        System.out.println(Ops.call());
    }
}
