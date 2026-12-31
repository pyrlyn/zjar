package com.example;

// A static field that holds an object of a class that is not in the JAR.
public class Main {
    static ModuleLayer name;

    public static void main(String[] args) {
        System.out.println(name == null ? 1 : 0);
    }
}
