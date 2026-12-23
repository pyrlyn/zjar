package com.example;

/** A cast of an array to an interface of the JAR, which is in another module. */
public final class Main {
    interface Named {
        int name();
    }

    static Object pick(int i) {
        return new int[i];
    }

    public static void main(String[] args) {
        System.out.println(((Named) pick(2)).name());
    }
}
