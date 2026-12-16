package com.example;

public class Main {
    interface Util {
        static int triple(int x) {
            return x * 3;
        }
    }

    public static void main(String[] args) {
        System.out.println(Util.triple(2));
    }
}
