package com.example;

/** A cast lets null through, and the message names what was cast. */
public final class Main {
    static class Base {
    }

    static final class Derived extends Base {
        int value = 5;
    }

    static Object pick(int i) {
        return i == 0 ? new Derived() : null;
    }

    public static void main(String[] args) {
        for (int i = 0; i < 2; i++) {
            System.out.println(((Derived) pick(i)).value);
        }
    }
}
