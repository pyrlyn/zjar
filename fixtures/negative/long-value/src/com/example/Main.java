package com.example;

public final class Main {
    private Main() {
    }

    static long twice(int v) {
        return 2L * v;
    }

    public static void main(String[] args) {
        System.out.println((int) twice(21));
    }
}
