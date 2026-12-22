package com.example;

// Each size is checked, also one that no array would have.
public final class Main {
    static int size(int a, int b, int c) {
        return new long[a][b][c].length;
    }

    public static void main(String[] args) {
        System.out.println(size(0, 3, 4));
        System.out.println(size(0, -2, -3));
    }
}
