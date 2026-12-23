package com.example;

public final class Main {
    static int[] row(int[][] rows, int i) {
        return rows[i];
    }

    public static void main(String[] args) {
        int[][] rows = {{1}, {2}};
        for (int i = 0; i < 3; i++) System.out.println(row(rows, i)[0]);
    }
}
