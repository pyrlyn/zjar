package com.example;

// A loop writes to the parameter only after this use.
public final class Main {
    static short[] shared;

    static int last(int n, short[] a) {
        int s = 0;
        for (int i = 0; i < n; i++) {
            s += a[i];
            a = shared;
        }
        return s;
    }

    static int copy(int n) {
        float[] a = null;
        if (n == 0) a = new float[1];
        return (int) a[0];
    }

    public static void main(String[] args) {
        System.out.println(last(1, new short[] {4}));
        System.out.println(copy(0));
        System.out.println(copy(1));
    }
}
