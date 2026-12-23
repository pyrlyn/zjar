package com.example;

/** Two exceptions that name each other as their cause. */
public class Main {
    static class Failure extends RuntimeException {
        Throwable other;

        Failure(String message) {
            super(message);
        }

        @Override
        public Throwable getCause() {
            return other;
        }
    }

    public static void main(String[] args) {
        Failure one = new Failure("one");
        Failure two = new Failure("two");
        one.other = two;
        two.other = new RuntimeException("between", one);
        throw one;
    }
}
