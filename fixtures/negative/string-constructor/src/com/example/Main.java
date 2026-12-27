package com.example;

/** Java can decode bytes into a String, and zjar does not yet. */
public final class Main {
    public static void main(String[] args) {
        System.out.println(new String(new byte[] {'a'}));
    }
}
