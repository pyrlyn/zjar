package com.example;

/** `System.out` in a static field when `main` returns. It is no object that zjar made. */
public final class Main {
    static final class Box {
        int value = 3;
    }

    static Object chosen;
    static Object returned;
    static Object made;
    static Object replaced;
    static int zero;

    static Object pick(int i) {
        return i == 0 ? System.out : new Box();
    }

    public static void main(String[] args) {
        chosen = zero == 0 ? System.out : new Box();
        returned = pick(0);
        made = pick(1);
        for (int i = 0; i < 1000; i++) replaced = pick(i & 1);
        replaced = pick(0);
        System.out.println(chosen == returned ? 1 : 2);
        System.out.println(made == returned ? 3 : 4);
        System.out.println(replaced == null ? 5 : 6);
    }
}
