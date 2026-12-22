package com.example;

// Two instructions with the same array and index: the load fails.
public final class Main {
    static int index = -1;

    public static void main(String[] args) {
        long[] a = {1};
        a[index + 1]++;
        System.out.println(a[0]);
        a[index]++;
    }
}
