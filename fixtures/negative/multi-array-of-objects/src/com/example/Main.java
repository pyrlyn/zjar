package com.example;

/** One instruction makes an array of arrays of objects. It is refused. */
public final class Main {
    private Main() {
    }

    static int size(int n) {
        Object[][] a = new Object[n][2];
        return a.length;
    }

    public static void main(String[] args) {
        System.out.println(size(3));
    }
}
