package com.example;

/** A loader that loads a class. */
public final class Main {
    public static void main(String[] args) throws ClassNotFoundException {
        System.out.println(Main.class.getClassLoader().loadClass("com.example.Main"));
    }
}
