package com.example;

/** A format from the command line. No text of the program has a date, so zjar leaves dates out. */
public class Main {
    public static void main(String[] args) {
        if (args.length != 0) System.out.printf(args[0], 0L);
        else System.out.printf("%d%n", 1L);
    }
}
