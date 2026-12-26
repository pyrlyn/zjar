package com.example;

/** Objects have fields, but no methods other than constructors yet. */
public final class Main {
    int get() {
        return 1;
    }

    public static void main(String[] args) {
        System.out.println(new Main().get());
    }
}
