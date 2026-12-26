package com.example;

// Only constructors without parameters of the exception classes are there.
public class Main {
    public static void main(String[] args) {
        try {
            throw new RuntimeException();
        } catch (RuntimeException e) {
            System.out.println(e.getCause() == null ? 1 : 2);
        }
    }
}
