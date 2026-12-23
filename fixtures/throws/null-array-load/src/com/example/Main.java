package com.example;

// A parameter that is null.
public final class Main {
    static int first(long n, int[] a) {
        return a[0];
    }

    public static void main(String[] args) {
        System.out.println(first(1, new int[] {5}));
        System.out.println(first(1, null));
    }
}
