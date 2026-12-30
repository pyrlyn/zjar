package com.example;

/** A thread cannot be stopped from outside. */
public class Main {
    @SuppressWarnings({"deprecation", "removal"})
    public static void main(String[] args) {
        Thread.currentThread().stop();
    }
}
