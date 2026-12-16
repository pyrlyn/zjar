package com.example;

public final class Main {
    private Main() {
    }

    static long div(long a, long b) {
        return a / b;
    }

    public static void main(String[] args) {
        System.out.println(div(Long.MIN_VALUE, -1));
    }
}
