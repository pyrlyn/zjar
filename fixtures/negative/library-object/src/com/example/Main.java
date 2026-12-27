package com.example;

/** The class is in the JDK, and not in the JAR. */
public final class Main {
    public static void main(String[] args) {
        java.net.Socket b = new java.net.Socket();
        System.out.println(b == null ? 1 : 0);
    }
}
