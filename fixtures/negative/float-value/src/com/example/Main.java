package com.example;

public final class Main {
    private Main() {
    }

    static float half(float v) {
        return v / 2.0f;
    }

    public static void main(String[] args) {
        System.out.println(half(5.0f) < 3.0f ? 1 : 0);
    }
}
