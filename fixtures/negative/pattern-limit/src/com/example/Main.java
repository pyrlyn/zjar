package com.example;

/** The last string before the call is not the pattern. */
public final class Main {
    public static void main(String[] args) {
        System.out.println("a,b".split("(,)", ",".length()).length);
    }
}
