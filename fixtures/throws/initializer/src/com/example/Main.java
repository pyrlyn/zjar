package com.example;

// The division fails while two initializers run. The first one wraps the
// exception, the other passes the error on. Nothing is printed after it.
public class Main {
    public static void main(String[] args) {
        System.out.println(0);
        System.out.println(Outer.value);
    }
}

class Outer {
    static int value = 3;

    static {
        System.out.println(1);
        value = Inner.half(0);
        System.out.println(-1);
    }
}

class Inner {
    static int value = 1;

    static {
        System.out.println(2);
        value = half(0);
        System.out.println(-2);
    }

    static int half(int n) {
        return 1 / n;
    }
}
