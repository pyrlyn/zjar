package com.example;

// Java itself calls getMessage when it reports the exception, and zjar does
// not run code for that.
public class Main {
    static class Failure extends RuntimeException {
        public String getMessage() {
            return null;
        }
    }

    public static void main(String[] args) {
        throw new Failure();
    }
}
