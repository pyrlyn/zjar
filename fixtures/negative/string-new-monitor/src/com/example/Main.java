package com.example;

/** There is no string to lock before its constructor ran. */
public final class Main {
    public static void main(String[] args) {
        Ops.lock();
    }
}
