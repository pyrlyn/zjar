package com.example;

import java.io.PrintStream;

// Java itself calls this method when it reports the exception.
public class Main {
    static class Failure extends RuntimeException {
        @Override
        public void printStackTrace(PrintStream stream) {
        }
    }

    public static void main(String[] args) {
        throw new Failure();
    }
}
