package com.example;

public final class Main {
    private Main() {
    }

    static float wrap(float v) {
        return v % 360.0f;
    }

    public static void main(String[] args) {
        System.out.println(wrap(725.0f) > 0.0f ? 1 : 0);
    }
}
