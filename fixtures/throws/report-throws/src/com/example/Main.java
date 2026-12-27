package com.example;

/** What a method throws that the report calls ends the report. */
public class Main {
    static class Failure extends RuntimeException {
        @Override
        public String toString() {
            throw new IllegalStateException("in toString");
        }
    }

    public static void main(String[] args) {
        throw new RuntimeException("outer", new Failure());
    }
}
