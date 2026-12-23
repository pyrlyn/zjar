package com.example;

import java.io.PrintStream;

/** The report goes to the stream that the program sets. */
public class Main {
    public static void main(String[] args) {
        PrintStream before = System.err;
        System.setErr(System.out);
        System.err.println("to stdout");
        new RuntimeException("printed").printStackTrace();
        System.setErr(new PrintStream(before) {
            @Override
            public void print(String text) {
                super.print("[" + text + "]");
            }

            @Override
            public void println(Object line) {
                super.println("| " + line);
            }
        });
        throw new RuntimeException("reported", new RuntimeException("cause"));
    }
}
