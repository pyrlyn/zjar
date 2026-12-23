package com.example;

public class Main {
    static class Fails {
        static int value = fail();

        static int fail() {
            throw new RuntimeException("why", new Exception("really"));
        }
    }

    public static void main(String[] args) {
        System.out.println(Fails.value);
    }
}
