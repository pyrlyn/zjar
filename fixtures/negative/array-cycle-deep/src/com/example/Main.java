package com.example;

/** An array of `Object[]` can hold itself: it is an `Object[]` too. */
public final class Main {
    public static void main(String[] args) {
        Object[][] rows = new Object[1][];
        rows[0] = rows;
        System.out.println(rows.length);
    }
}
