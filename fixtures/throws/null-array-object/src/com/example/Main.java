package com.example;

/** The message names an element of an array of objects. */
public final class Main {
    static class Base {
        int value;
    }

    static final class Derived extends Base {
    }

    public static void main(String[] args) {
        Base[][] rows = {{new Base()}, {null}};
        for (int i = 0; i < 2; i++) {
            System.out.println(rows[i][0].value);
        }
    }
}
