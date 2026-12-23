package com.example;

/** What `toString` throws comes out of `println`. */
public final class Main {
    @Override
    public String toString() {
        throw new IllegalStateException("no text");
    }

    public static void main(String[] args) {
        System.out.println("before");
        System.out.println(new Main());
    }
}
