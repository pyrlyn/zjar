package com.example;

/** The class is in the JDK, and not in the JAR. */
public final class Main {
    public static void main(String[] args) {
        java.lang.management.MemoryUsage b = new java.lang.management.MemoryUsage(0, 0, 0, 0);
        System.out.println(b == null ? 1 : 0);
    }
}
