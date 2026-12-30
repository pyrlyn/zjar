package com.example;

/** `Throwable` could have a method that zjar does not know. Java would call it. */
public final class Main {
    interface Coded {
        default int code() {
            return 1;
        }
    }

    static final class Failure extends RuntimeException implements Coded {
    }

    public static void main(String[] args) {
        System.out.println(new Failure().code());
    }
}
