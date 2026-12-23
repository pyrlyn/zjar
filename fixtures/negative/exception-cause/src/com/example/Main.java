package com.example;

public class Main {
    public static void main(String[] args) {
        throw new IllegalStateException(new RuntimeException());
    }
}
