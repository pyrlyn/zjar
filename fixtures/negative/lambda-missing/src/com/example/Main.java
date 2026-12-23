package com.example;

public final class Main {
    static void show(Object value) {
        System.out.println(value);
    }

    public static void main(String[] args) {
        System.out.println(Cases.show() != null);
    }
}
