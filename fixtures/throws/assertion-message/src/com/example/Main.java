package com.example;

// The constructor takes any object.
public class Main {
    public static void main(String[] args) {
        System.out.println("before");
        throw new AssertionError("message");
    }
}
