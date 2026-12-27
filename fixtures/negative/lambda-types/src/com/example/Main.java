package com.example;

public final class Main {
    static void show(Long value) {
        System.out.println(value);
    }

    public static void main(String[] args) {
        Cases.show().accept(1);
    }
}
