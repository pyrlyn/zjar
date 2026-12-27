package com.example;

/** No constant has the name, and nothing in the program catches anything. */
public final class Main {
    enum Color {
        RED, GREEN
    }

    private Main() {
    }

    public static void main(String[] args) {
        System.out.println(Color.valueOf("RED"));
        System.out.println(Color.valueOf("PINK"));
    }
}
