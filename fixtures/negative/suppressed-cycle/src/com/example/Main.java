package com.example;

// The field can close a circle through the suppressed exceptions.
public class Main {
    static class Failure extends RuntimeException {
        Throwable first;
    }

    public static void main(String[] args) {
        Failure failure = new Failure();
        RuntimeException other = new RuntimeException();
        failure.first = other;
        other.addSuppressed(failure);
    }
}
