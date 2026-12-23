package com.example;

// Ops, from Gen.java, reads Integer.SIZE. The JVM prints 32; javac would have
// copied the constant.
public class Main {
    public static void main(String[] args) {
        System.out.println(Ops.get());
    }
}
