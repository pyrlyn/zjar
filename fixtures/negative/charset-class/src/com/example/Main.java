package com.example;

/** Java does not let a program use the classes in sun/nio/cs. Gen.java writes the class Hidden, which does. */
public final class Main {
    public static void main(String[] args) {
        System.out.println(Hidden.make());
    }
}
