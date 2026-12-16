package com.example;

public final class Main {
    private Main() {
    }

    static double wrap(double v) {
        return v % 360.0;
    }

    public static void main(String[] args) {
        System.out.println(wrap(725.0) < 10.0 ? 1 : 0);
    }
}
