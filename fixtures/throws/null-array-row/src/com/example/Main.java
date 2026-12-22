package com.example;

// A sum as an index has no name.
public final class Main {
    static int put(int[][][][] a, int i, int[] row) {
        a[1][i + 1][0] = row;
        return a[1][i + 1].length;
    }

    public static void main(String[] args) {
        int[] row = {1};
        System.out.println(put(new int[2][3][1][], 1, row));
        System.out.println(put(new int[2][3][][], 1, row));
    }
}
