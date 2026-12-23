package com.example;

// The launcher fails before main when it initializes the class.
public class Main {
    static long zero;
    static long value = 1 % zero;

    public static void main(String[] args) {
        System.out.println(value);
    }
}
