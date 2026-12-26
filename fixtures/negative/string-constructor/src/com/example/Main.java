package com.example;

/** Java has constructors of String, and zjar does not yet. */
public final class Main {
    public static void main(String[] args) {
        System.out.println(new String() == "" ? 1 : 0);
    }
}
