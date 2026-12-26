package com.example;

/** An array holds only objects of the class that it was made for. */
public final class Main {
    static class Base {
    }

    static final class Derived extends Base {
    }

    static int put(Base[] array, Base base) {
        array[0] = base;
        return array.length;
    }

    public static void main(String[] args) {
        System.out.println(put(new Base[1], new Derived()));
        System.out.println(put(new Derived[2], new Derived()));
        System.out.println(put(new Derived[3], null));
        System.out.println(put(new Derived[4], new Base()));
    }
}
