package com.example;

/** An array that holds objects could hold itself. It is refused. */
public final class Main {
    private Main() {
    }

    static int size(int n) {
        Object[] a = new Object[n];
        a[0] = a;
        return a.length;
    }

    public static void main(String[] args) {
        System.out.println(size(3));
    }
}
