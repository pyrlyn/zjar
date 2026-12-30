package com.example;

/** A cast to a class that is not in the JAR. */
public final class Main {
    static Object pick() {
        return null;
    }

    public static void main(String[] args) {
        System.out.println((ModuleLayer) pick() == null ? 1 : 0);
    }
}
