package com.example;

// Ops, from Gen.java, reads an instance field with getstatic. The JVM throws
// IncompatibleClassChangeError (JVMS 6.5 getstatic).
public class Main {
    public static void main(String[] args) {
        System.out.println(Ops.get());
    }
}
