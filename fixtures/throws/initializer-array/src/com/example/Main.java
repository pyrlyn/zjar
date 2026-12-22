package com.example;

// An initializer indexes past the end of an array.
public final class Main {
    static final int[] TABLE = new int[2];
    static int value = TABLE[2];

    public static void main(String[] args) {
        System.out.println(value);
    }
}
