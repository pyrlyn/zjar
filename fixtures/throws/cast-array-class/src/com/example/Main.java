package com.example;

/** A cast between arrays of objects. */
public final class Main {
    static class Base {
    }

    static final class Derived extends Base {
    }

    static Object pick() {
        return new Base[1];
    }

    public static void main(String[] args) {
        System.out.println(((Base[]) pick()).length);
        System.out.println(((Derived[]) pick()).length);
    }
}
