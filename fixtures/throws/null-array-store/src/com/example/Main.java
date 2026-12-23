package com.example;

// A static field that is null. The value and the index come first.
public final class Main {
    static boolean[] flags;

    static int index() {
        System.out.println(1);
        return -1;
    }

    static boolean value() {
        System.out.println(2);
        return true;
    }

    public static void main(String[] args) {
        flags[index()] = value();
    }
}
