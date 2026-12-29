package com.example;

/** Nothing can catch what the initializer of the main class throws. */
public class Main {
    static final int VALUE = first(0);

    static int first(int by) {
        return second(by);
    }

    static int second(int by) {
        try {
            return 1 / by;
        } catch (ArithmeticException e) {
            throw new IllegalStateException("no value", e);
        }
    }

    public static void main(String[] args) {
    }
}
