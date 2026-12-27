package com.example;

/** It finds the constants through an object of java.lang.Class. */
public final class Main {
    enum Color {
        RED, GREEN
    }

    private Main() {
    }

    public static void main(String[] args) {
        System.out.println(Color.valueOf("RED"));
    }
}
