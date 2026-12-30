package com.example;

/** A loader that makes a class out of bytes. */
public final class Main extends ClassLoader {
    public static void main(String[] args) {
        System.out.println(new Main().defineClass("com.example.Made", new byte[0], 0, 0));
    }
}
