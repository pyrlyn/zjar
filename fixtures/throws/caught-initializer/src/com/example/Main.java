package com.example;

// As throws/initializer, but the program has handlers. An exception in one
// initializer is the cause of an error, which the next one passes on.
public class Main {
    static int zero;

    static class Inner {
        static {
            System.out.println(2);
            if (zero == 0) throw new IllegalStateException();
        }

        static int get() {
            return 1;
        }
    }

    static class Outer {
        static int value;

        static {
            System.out.println(1);
            try {
                value = Inner.get();
            } catch (IllegalStateException e) {
                System.out.println(-1);
            }
        }
    }

    public static void main(String[] args) {
        System.out.println(Outer.value);
    }
}
