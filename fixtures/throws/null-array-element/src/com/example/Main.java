package com.example;

// Java names the element that was null.
public final class Main {
    static int[][] rows = {{1}, null};

    public static void main(String[] args) {
        for (int i = 0; i < 2; i++) System.out.println(rows[i][0]);
    }
}
