package com.example;

// main is inherited, but the launcher still initializes Main.
public class Main extends Base {
    static {
        System.out.println(1);
    }
}

class Base {
    public static void main(String[] args) {
        System.out.println(2);
    }
}
