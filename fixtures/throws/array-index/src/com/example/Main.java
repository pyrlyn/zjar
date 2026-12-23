package com.example;

// One past the end.
public final class Main {
    public static void main(String[] args) {
        int[] a = new int[3];
        for (int i = 0; i <= a.length; i++) {
            a[i] = i;
            System.out.println(a[i]);
        }
    }
}
