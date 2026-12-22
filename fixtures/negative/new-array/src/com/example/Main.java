package com.example;

/** Arrays are not supported yet: the allocation is refused. */
public final class Main {
    private Main() {
    }

    static int size(int n) {
        int[] a = new int[n];
        return a.length;
    }

    public static void main(String[] args) {
        System.out.println(size(3));
    }
}
