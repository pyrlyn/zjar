package com.example;

/** The class is in the JDK, and not in the JAR. */
public final class Main {
    public static void main(String[] args) {
        StringBuffer b = new StringBuffer();
        System.out.println(b == null ? 1 : 0);
    }
}
