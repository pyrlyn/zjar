package com.example;

public final class Main {
    private Main() {
    }

    static double half(double v) {
        return v / 2.0;
    }

    public static void main(String[] args) {
        System.out.print(half(5.0));
    }
}
