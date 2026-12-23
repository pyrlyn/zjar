package com.example;

// The result of a method that is null.
public final class Main {
    static double[] none(int n, long[] a, boolean b) {
        return null;
    }

    public static void main(String[] args) {
        System.out.println(none(1, null, true).length);
    }
}
