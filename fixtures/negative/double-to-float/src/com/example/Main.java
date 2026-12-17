package com.example;

public final class Main {
    private Main() {
    }

    static double half(double v) {
        return v / 2.0;
    }

    public static void main(String[] args) {
        System.out.println((float) half(42.0) < 30.0f ? 1 : 0);
    }
}
