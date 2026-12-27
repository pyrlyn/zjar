package com.example;

/** Reflection: a class does not know its type parameters. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        System.out.println(Main.class.toGenericString());
    }
}
