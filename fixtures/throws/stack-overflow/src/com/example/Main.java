package com.example;

// Nothing catches anything here, and the method has no result that needs it.
public class Main {
    static int depth;

    static void down(String text) { depth++; down(text); }

    public static void main(String[] args) {
        System.out.println("before");
        down(new String("text"));
        System.out.println("after");
    }
}
