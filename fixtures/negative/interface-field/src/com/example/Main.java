package com.example;

/**
 * The JVM lets any object into a field whose type is an interface (JVMS
 * 4.10.1.2). The search for cycles relies on the type, so zjar accepts only
 * an object of a class that is known to implement it.
 */
public final class Main {
    interface Shape {
    }

    static Shape shape;

    public static void main(String[] args) {
        Ops.put();
        System.out.println(shape == null ? 1 : 0);
    }
}
