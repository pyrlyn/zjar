package com.example;

/** A pattern that is not known when zjar compiles. */
public final class Main {
    public static void main(String[] args) {
        String by = args.length == 0 ? "," : args[0];
        System.out.println("a,b".split(by).length);
    }
}
