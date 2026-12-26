package com.example;

// The initializer of the superclass has failed, and that of Child never ran.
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
            System.out.println(Child.own);
        } catch (ExceptionInInitializerError e) {
            System.out.println(1);
        }
        System.out.println(Child.own);
    }
}
