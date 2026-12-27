package com.example;

/** The class is in the JDK, and not in the JAR. */
public final class Main {
    public static void main(String[] args) {
        java.util.Date b = new java.util.Date();
        System.out.println(b == null ? 1 : 0);
    }
}
