package com.example;

import java.io.Closeable;
import java.io.PrintStream;

/** Text for a closed stream is lost. */
public class Main {
    public static void main(String[] args) throws Exception {
        System.err.println("Exception");
        System.out.print("half \uD83D");
        try (PrintStream out = System.out) {
            System.err.println(out instanceof AutoCloseable);
        }
        System.out.println("lost");
        System.out.close();
        Closeable err = System.err;
        System.err.println("last");
        err.close();
        System.err.println("lost");
        throw new Exception("not reported");
    }
}
