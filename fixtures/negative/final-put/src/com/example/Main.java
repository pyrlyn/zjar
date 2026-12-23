package com.example;

// Ops, from Gen.java, sets a final field outside its initializer. The JVM
// throws IllegalAccessError (JVMS 6.5 putstatic).
public class Main {
    public static void main(String[] args) {
        Ops.set();
    }
}
