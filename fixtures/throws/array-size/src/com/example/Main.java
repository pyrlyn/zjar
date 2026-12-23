package com.example;

// The size is checked when the array is made.
public final class Main {
    static int make(int n) {
        return new byte[n].length;
    }

    public static void main(String[] args) {
        System.out.println(make(0));
        System.out.println(make(-5));
    }
}
