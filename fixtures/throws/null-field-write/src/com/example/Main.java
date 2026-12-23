package com.example;

/** The value is computed before the null check. */
public final class Main {
    static class Box {
        long value;
    }

    static int shown(int v) {
        System.out.println(v);
        return v;
    }

    static void set(int first, long wide, Box box) {
        box.value = shown(5);
    }

    public static void main(String[] args) {
        set(1, 2, new Box());
        set(1, 2, null);
    }
}
