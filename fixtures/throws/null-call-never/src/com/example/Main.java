package com.example;

/** The program makes no object of the class, so no method can run. */
public final class Main {
    abstract static class Never {
        abstract Never next(char c, float[][] rows);
    }

    static Never none(int i) {
        System.out.println(i);
        return null;
    }

    public static void main(String[] args) {
        none(1).next('a', null);
    }
}
