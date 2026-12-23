package com.example;

// zjar ends the program when no memory is left, so a handler for that would
// never run.
public class Main {
    public static void main(String[] args) {
        try {
            System.out.println(new int[1].length);
        } catch (OutOfMemoryError e) {
            System.out.println(2);
        }
    }
}
