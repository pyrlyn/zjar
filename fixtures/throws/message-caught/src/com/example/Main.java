package com.example;

// Each cause gets a line.
public class Main {
    static class Failure extends Exception {
        Failure(String message, Throwable cause) {
            super(message, cause);
        }
    }

    static int divide(int a, int b) {
        return a / b;
    }

    public static void main(String[] args) throws Failure {
        try {
            try {
                System.out.println(divide(1, 0));
            } catch (ArithmeticException e) {
                throw new Failure("first".concat("!"), e);
            }
        } catch (Failure e) {
            System.out.println(e.getMessage());
            throw new Failure("second", e);
        }
    }
}
