package com.example;

public class Main {
    static class Failure extends RuntimeException {
        @Override
        public String getLocalizedMessage() {
            return "own text";
        }
    }

    static class Bad {
        static {
            if (true) throw new Failure();
        }

        static void call() {
        }
    }

    public static void main(String[] args) {
        Bad.call();
    }
}
