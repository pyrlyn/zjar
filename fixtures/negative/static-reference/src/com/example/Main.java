package com.example;

// A static field that holds a reference.
public class Main {
    static String name;

    public static void main(String[] args) {
        System.out.println(name == null ? 1 : 0);
    }
}
