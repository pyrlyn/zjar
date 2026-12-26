package com.example;

// The second use of a class whose initializer has failed tells why.
public class Main {
    static int zero;

    static class Bad {
        static int value = 1 / zero;
    }

    static class Child extends Bad {
        static int own = Main.zero;
    }

    public static void main(String[] args) {
        try {
            System.out.println(Bad.value);
        } catch (ExceptionInInitializerError e) {
            System.out.println(1);
        }
        System.out.println(Bad.value);
    }
}
