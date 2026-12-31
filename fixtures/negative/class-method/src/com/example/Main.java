package com.example;

/** Reflection: a class does not know its nest. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        System.out.println(Main.class.getNestHost());
    }
}
