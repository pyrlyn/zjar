package com.example;

// Runs past handlers that do not match and through two finally blocks.
public class Main {
    static int inner(int[] data, int at) {
        try {
            return data[at];
        } catch (ArithmeticException e) {
            return -1;
        } finally {
            System.out.println(2);
        }
    }

    public static void main(String[] args) {
        System.out.println(1);
        try {
            System.out.println(inner(new int[3], 3));
        } catch (NullPointerException e) {
            System.out.println(-2);
        } finally {
            System.out.println(3);
        }
        System.out.println(-3);
    }
}
