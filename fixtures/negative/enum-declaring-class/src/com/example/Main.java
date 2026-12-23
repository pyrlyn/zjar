package com.example;

/** There are no objects of java.lang.Class. */
public final class Main {
    enum Color {
        RED, GREEN
    }

    private Main() {
    }

    public static void main(String[] args) {
        System.out.println(Color.RED.getDeclaringClass() == null);
    }
}
