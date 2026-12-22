package com.example;

/** One instruction makes an array of arrays with several sizes. It is refused. */
public final class Main {
    private Main() {
    }

    static int size(int n) {
        int[][] a = new int[n][2];
        return a.length;
    }

    public static void main(String[] args) {
        System.out.println(size(3));
    }
}
