package com.example;

// A zero int divisor for a remainder in main itself, reached in the third
// iteration of a loop.
public class Main {
    public static void main(String[] args) {
        int x = -7;
        for (int y = 2; y >= -2; y--) {
            System.out.println(x % y);
        }
    }
}
