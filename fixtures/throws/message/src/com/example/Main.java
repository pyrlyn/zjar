package com.example;

// The message ends in half a surrogate pair.
public class Main {
    public static void main(String[] args) {
        System.out.println(1);
        throw new IllegalStateException("top \u0416 \ud83d", new RuntimeException(new Exception("")));
    }
}
