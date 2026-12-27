package com.example;

/** Reflection: there is no list of the interfaces of a class. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        System.out.println(Main.class.getInterfaces().length);
    }
}
