package com.example;

public class Main {
    static RuntimeException pick(int n) {
        return n == 0 ? null : new RuntimeException();
    }

    public static void main(String[] args) {
        System.out.println(1);
        throw pick(0);
    }
}
