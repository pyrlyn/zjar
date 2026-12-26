package com.example;

/** Java throws an ArrayStoreException for the store. zjar has no such check yet and refuses it. */
public final class Main {
    private Main() {
    }

    static int put() {
        int[][] rows = {{1}};
        Object[] objects = rows;
        objects[0] = new long[1];
        return rows[0][0];
    }

    public static void main(String[] args) {
        System.out.println(put());
    }
}
