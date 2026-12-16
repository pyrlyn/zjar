package com.example;

public final class Main {
    private Main() {
    }

    static double half(int v) {
        return v * 0.5;
    }

    public static void main(String[] args) {
        System.out.println((int) half(42));
    }
}
