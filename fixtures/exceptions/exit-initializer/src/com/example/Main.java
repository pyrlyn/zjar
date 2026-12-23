package com.example;

public class Main {
    static class First {
        static int value = 1;

        static {
            System.out.println("first");
            if (value == 1) {
                System.exit(-1);
            }
            System.out.println("not here");
        }
    }

    public static void main(String[] args) {
        try {
            System.out.println(First.value);
        } catch (Throwable e) {
            System.out.println("not here");
        }
    }
}
