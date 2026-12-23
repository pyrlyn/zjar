package com.example;

/** The index is checked before what is stored. */
public final class Main {
    static class Base {
    }

    static final class Derived extends Base {
    }

    public static void main(String[] args) {
        Base[] array = new Derived[2];
        array[2] = new Base();
    }
}
