package com.example;

/** The message names the call that returned null. */
public final class Main {
    static class Leaf {
        int value() {
            return 3;
        }

        Leaf other(short s, boolean[] flags) {
            return null;
        }
    }

    public static void main(String[] args) {
        System.out.println(new Leaf().value());
        System.out.println(new Leaf().other((short) 1, null).value());
    }
}
