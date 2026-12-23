package com.example;

/** The first half of a character waits in System.err when the program fails. */
public final class Main {
    public static void main(String[] args) {
        System.out.println("before");
        System.out.print('\ud83d');
        System.err.print("text \ud83d");
        throw new IllegalStateException("end");
    }
}
