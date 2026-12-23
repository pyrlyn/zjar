package com.example;

// An exception class of the program itself, with fields and a nested name.
public class Main {
    static class Failure extends RuntimeException {
        int[] data = {1};
    }

    public static void main(String[] args) {
        System.out.println(1);
        throw new Failure();
    }
}
