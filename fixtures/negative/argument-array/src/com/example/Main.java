package com.example;

/** The argument of main does not exist in the compiled program. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        System.out.println(args.length);
    }
}
