package com.example;

/** A cast to a class that the object is not of. */
public final class Main {
    static class Base {
    }

    static final class Derived extends Base {
        int value = 5;
    }

    static int read(Base base) {
        return ((Derived) base).value;
    }

    public static void main(String[] args) {
        System.out.println(read(new Derived()));
        System.out.println(read(new Base()));
    }
}
