package com.example;

/** The report calls `getMessage` through the methods of Java that are not overridden. */
public class Main {
    static class Failure extends IllegalStateException {
        @Override
        public String getMessage() {
            return "own message";
        }
    }

    public static void main(String[] args) {
        throw new Failure();
    }
}
