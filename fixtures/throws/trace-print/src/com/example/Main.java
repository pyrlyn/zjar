package com.example;

import java.io.PrintStream;

/** Java itself calls the method to report the exception. */
public class Main {
    static class Failure extends RuntimeException {
        @Override
        public void printStackTrace(PrintStream stream) {
            stream.println("own report, to System.err: " + (stream == System.err));
            super.printStackTrace(stream);
        }
    }

    public static void main(String[] args) {
        throw new Failure();
    }
}
