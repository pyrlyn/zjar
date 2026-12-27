package com.example;

// The field is set once, but the other exception can hold this one later.
public class Main {
    static class Failure extends RuntimeException {
        final Throwable first;

        Failure(Throwable first) {
            this.first = first;
        }
    }

    public static void main(String[] args) {
        RuntimeException other = new RuntimeException();
        other.addSuppressed(new Failure(other));
    }
}
